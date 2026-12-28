package com.aegis.ui;

import java.util.function.Function;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.*;

final class SessionActivityPane extends VBox {
    private static final String INK = "#19293c", MUTED = "#52677e", BLUE = "#0b57ad";
    private final SessionDiagnostics model = new SessionDiagnostics();
    private final TableView<SessionDiagnostics.Event> table = new TableView<>();
    private final TextField search = new TextField();
    private final ComboBox<String> outcomes = new ComboBox<>();
    private final VBox details = new VBox(6);
    private final Button copy = new Button("Copy visible log");
    private final Button clear = new Button("Clear view");
    private final Label info = label("Local and temporary. This is not a saved audit record.", 11, false, MUTED);
    private final HBox body = new HBox();

    SessionActivityPane() {
        setStyle("-fx-background-color:white;-fx-font-family:'Segoe UI';-fx-border-color:#dce4ed;-fx-border-width:1 0 0 0;");
        Label title = label("Session Activity", 15, true, INK);
        Label badge = label("DIAGNOSTICS", 10, true, BLUE);
        badge.setPadding(new Insets(3, 7, 3, 7));
        badge.setStyle(badge.getStyle() + "-fx-background-color:#e9f1fc;-fx-background-radius:4;");
        search.setId("activity-search");
        search.setAccessibleText("Search event code, operation ID, or detail");
        search.setPromptText("Find event or operation ID");
        search.setPrefWidth(182);
        search.setMinWidth(110);
        outcomes.getItems().setAll("All outcomes", "FAILED", "BLOCKED", "CANCELLED", "COMPLETE",
                "STARTED", "SKIPPED", "INFO");
        outcomes.setValue("All outcomes");
        outcomes.setId("activity-outcome");
        outcomes.setAccessibleText("Filter by diagnostic outcome");
        outcomes.setPrefWidth(120);
        styleAction(copy);
        styleAction(clear);
        copy.setId("activity-copy");
        clear.setId("activity-clear");
        clear.setTooltip(new Tooltip("Clears only temporary session diagnostics."));
        HBox header = new HBox(8, title, badge, spacer(), search, outcomes, copy, clear);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(8, 12, 8, 12));

        table.setId("activity-events");
        table.setAccessibleText("Temporary session diagnostic events");
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setFixedCellSize(27);
        table.setPlaceholder(label("No matching session events.", 12, false, MUTED));
        table.setMinWidth(0);
        table.setStyle("-fx-border-color:#dce4ed;-fx-border-width:1 0 1 0;-fx-font-size:12px;");
        table.getColumns().add(column("UTC time", 118, e -> e.utc().substring(11, 23), true, false));
        table.getColumns().add(column("Status", 88, SessionDiagnostics.Event::outcome, false, true));
        table.getColumns().add(column("Operation", 92, SessionDiagnostics.Event::operation, true, false));
        table.getColumns().add(column("Event code", 161, SessionDiagnostics.Event::code, true, false));
        table.getColumns().add(column("Detail", 252, SessionDiagnostics.Event::detail, false, false));
        table.getSelectionModel().selectedItemProperty().addListener((obs, old, e) -> inspect(e));

        details.setId("activity-inspector");
        details.setMinWidth(223);
        details.setPrefWidth(251);
        details.setPadding(new Insets(9, 12, 9, 12));
        details.setStyle("-fx-background-color:#f7f9fc;-fx-border-color:#dce4ed;-fx-border-width:1 0 1 1;");
        ScrollPane inspector = new ScrollPane(details);
        inspector.setFitToWidth(true);
        inspector.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        inspector.setMinWidth(232);
        inspector.setPrefWidth(260);
        inspector.setMaxWidth(290);
        inspector.setStyle("-fx-padding:0;-fx-background:white;-fx-background-color:white;");
        HBox.setHgrow(table, Priority.ALWAYS);
        body.getChildren().addAll(table, inspector);
        body.setMinHeight(108);
        VBox.setVgrow(body, Priority.ALWAYS);
        info.setPadding(new Insets(6, 12, 6, 12));
        info.setWrapText(true);
        getChildren().addAll(header, body, info);

        widthProperty().addListener((obs, old, width) -> {
            boolean wide = width.doubleValue() >= 1000;
            inspector.setManaged(wide);
            inspector.setVisible(wide);
            badge.setManaged(width.doubleValue() >= 790);
            badge.setVisible(width.doubleValue() >= 790);
        });
        search.textProperty().addListener((obs, old, value) -> refresh());
        outcomes.valueProperty().addListener((obs, old, value) -> refresh());
        clear.setOnAction(e -> { model.clear(); refresh(); });
        copy.setOnAction(e -> {
            if (table.getItems().isEmpty()) return;
            var content = new ClipboardContent();
            content.putString(SessionDiagnostics.copyText(table.getItems()));
            boolean saved = Clipboard.getSystemClipboard().setContent(content);
            info.setText(saved ? "Visible diagnostics copied. These are not a saved audit record."
                    : "Could not write to the system clipboard.");
        });
        refresh();
    }

    String operation(String prefix) { return model.operation(prefix); }

    void append(SessionDiagnostics.Event event) {
        model.add(event);
        refresh();
    }

    private void refresh() {
        var before = table.getSelectionModel().getSelectedItem();
        var matches = model.visible(search.getText(), outcomes.getValue());
        table.setItems(FXCollections.observableArrayList(matches));
        if (before != null && matches.contains(before)) table.getSelectionModel().select(before);
        else if (!matches.isEmpty()) table.getSelectionModel().selectFirst();
        else inspect(null);
        copy.setDisable(matches.isEmpty());
        clear.setDisable(model.visible("", "All outcomes").isEmpty());
    }

    private void inspect(SessionDiagnostics.Event event) {
        details.getChildren().setAll(label("SELECTED EVENT", 10, true, MUTED));
        if (event == null) {
            details.getChildren().add(label("Select an event to inspect it.", 12, false, MUTED));
            return;
        }
        details.getChildren().addAll(label(event.code(), 14, true, INK),
                label(event.operation() + "   /   " + event.utc(), 10, false, MUTED),
                new Separator(), label(event.detail(), 12, true, INK));
        event.facts().forEach((key, value) -> details.getChildren().add(label(key + ": " + value, 11, false, MUTED)));
    }

    private TableColumn<SessionDiagnostics.Event, String> column(String title, double width,
            Function<SessionDiagnostics.Event, String> value, boolean mono, boolean state) {
        var col = new TableColumn<SessionDiagnostics.Event, String>(title);
        col.setPrefWidth(width);
        col.setMinWidth(width == 252 ? 120 : width - 14);
        col.setSortable(false);
        col.setCellValueFactory(cell -> new ReadOnlyStringWrapper(value.apply(cell.getValue())));
        col.setCellFactory(c -> new TableCell<>() {
            @Override protected void updateItem(String text, boolean empty) {
                super.updateItem(text, empty);
                setText(empty ? null : text);
                if (empty || text == null || getTableRow().getItem() == null) {
                    setTooltip(null);
                    setAccessibleText(null);
                    setStyle("");
                    return;
                }
                var event = getTableRow().getItem();
                var hint = new StringBuilder(event.utc()).append("\n").append(event.operation())
                        .append("  ").append(event.code()).append("\n").append(event.detail());
                event.facts().forEach((key, value) -> hint.append("\n").append(key).append(": ").append(value));
                var tip = new Tooltip(hint.toString());
                setAccessibleText(hint.toString());
                setTooltip(tip);
                String color = state ? switch (text) {
                    case "FAILED", "BLOCKED" -> "#96381f";
                    case "COMPLETE" -> "#236244";
                    default -> MUTED;
                } : mono ? BLUE : INK;
                setStyle("-fx-text-fill:" + color + (mono ? ";-fx-font-family:'Consolas';-fx-font-size:11px;" : ";")
                        + (state ? "-fx-font-weight:700;" : ""));
            }
        });
        return col;
    }

    private static Label label(String text, int size, boolean bold, String color) {
        var label = new Label(text);
        label.setWrapText(true);
        label.setStyle("-fx-font-size:" + size + "px;-fx-text-fill:" + color + ";"
                + (bold ? "-fx-font-weight:700;" : ""));
        return label;
    }

    private static Region spacer() {
        var spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        return spacer;
    }

    private static void styleAction(Button button) {
        button.setMinHeight(26);
        button.setPrefHeight(26);
        button.setStyle("-fx-background-color:#f6f8fb;-fx-border-color:#d6e1ed;-fx-background-radius:6;"
                + "-fx-border-radius:6;-fx-text-fill:#253f58;-fx-font-size:12px;-fx-padding:0 8;");
    }
}
