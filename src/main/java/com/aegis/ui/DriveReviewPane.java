package com.aegis.ui;

import com.aegis.nativeio.DriveReviewInventory;
import com.aegis.nativeio.DriveReviewInventory.Drive;
import com.aegis.nativeio.DriveReviewInventory.Partition;
import com.aegis.nativeio.DriveReviewInventory.Protection;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.TextAlignment;

import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.Supplier;

/** A metadata-only view. Selecting a row never opens a raw disk handle. */
final class DriveReviewPane extends ScrollPane {
    private static final String INK = "#17283e", MUTED = "#50657c", BLUE = "#1458aa", RED = "#a54137";
    private static final String[] PALETTE = {"#2370bc", "#5d86b5", "#716a96", "#447f78"};
    private static final String GAP = "#b0bfce";
    private final TableView<Drive> table = new TableView<>();
    private final VBox partitionBox = new VBox(8);
    private final VBox inspector = new VBox(9);
    private final VBox safety = new VBox(3);
    private final VBox body = new VBox(12);
    private final StackPane workspace = new StackPane();
    private final VBox main = new VBox(10);
    private final Label loadNote = label("Windows reports the current devices and partitions. Erase is disabled.", 12, MUTED, false);
    private final Button refresh;
    private final ProgressIndicator spinner = new ProgressIndicator();
    private final Supplier<List<Drive>> quickLoad;
    private boolean loading;
    private final Supplier<List<Drive>> load;
    private boolean compact;

    DriveReviewPane(Runnable showImageEraser, Supplier<List<Drive>> quickLoad) {
        this(showImageEraser, quickLoad, DriveReviewInventory::load);
    }

    DriveReviewPane(Runnable showImageEraser, Supplier<List<Drive>> quickLoad, Supplier<List<Drive>> load) {
        this.quickLoad = quickLoad;
        this.load = load;
        setFitToWidth(true);
        setHbarPolicy(ScrollBarPolicy.NEVER);
        getStyleClass().add("aegis-page-scroll");
        body.setPadding(new Insets(18, 20, 20, 20));
        body.setStyle("-fx-background-color: white; -fx-font-family: 'Segoe UI';");
        body.setMinWidth(0);

        Label title = new Label("Drive Sanitizer");
        AegisDesign.heading(title);
        refresh = action("Refresh", AegisDesign.Mark.REFRESH);
        refresh.setOnAction(e -> refresh());
        Button images = action("Disk image eraser", AegisDesign.Mark.DOC);
        images.setOnAction(e -> showImageEraser.run());
        FlowPane heading = new FlowPane(10, 6, title, pill("READ-ONLY REVIEW", BLUE, "#e8f1ff"), refresh, images);
        heading.setAlignment(Pos.CENTER_LEFT);

        table.setId("drive-review-table");
        table.setMinWidth(0);
        table.setFixedCellSize(33);
        table.setPrefHeight(175);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(label("No disk information available.", 12, MUTED, false));
        table.getColumns().add(column("Disk", 52, 42, d -> Integer.toString(d.number())));
        table.getColumns().add(column("Physical device", 225, 115, Drive::model));
        table.getColumns().add(column("Bus", 80, 53, Drive::bus));
        table.getColumns().add(column("Capacity", 103, 70, d -> size(d.bytes())));
        table.getColumns().add(column("Status", 115, 96,
                drive -> loading && drive.protection() != Protection.WINDOWS ? "Loading details" : drive.status()));
        table.getSelectionModel().selectedItemProperty().addListener((o, before, selected) -> show(selected));
        partitionBox.setId("drive-review-partitions");
        inspector.setId("drive-review-inspector");
        panel(partitionBox, "white", 12);
        panel(inspector, "#f8fafc", 14);
        safety.setId("drive-review-safety");
        safety.setPadding(new Insets(9, 11, 9, 11));
        main.setMinWidth(0);
        main.getChildren().addAll(table, partitionBox, safety);
        spinner.setId("drive-review-loading");
        spinner.setMinSize(16, 16);
        spinner.setPrefSize(16, 16);
        spinner.setMaxSize(16, 16);
        spinner.setAccessibleText("Reading Windows disk information");
        spinner.setVisible(false);
        spinner.managedProperty().bind(spinner.visibleProperty());
        HBox loadStatus = new HBox(8, spinner, loadNote);
        loadStatus.setAlignment(Pos.CENTER_LEFT);
        body.getChildren().addAll(heading, loadStatus, workspace);
        setContent(body);
        layoutWorkspace(false);
        viewportBoundsProperty().addListener((o, before, after) -> {
            boolean narrow = after.getWidth() < 686;
            if (compact != narrow) layoutWorkspace(narrow);
        });
        show(null);
    }

    void refresh() {
        if (loading) return;
        setLoading(true);
        table.getSelectionModel().clearSelection();
        table.getItems().clear();
        show(null);
        acceptQuickSnapshot(quickLoad.get());

        Task<List<Drive>> task = new Task<>() {
            @Override protected List<Drive> call() {
                return load.get();
            }
        };
        task.setOnSucceeded(e -> {
            setLoading(false);
            List<Drive> rows = task.getValue();
            if (!rows.isEmpty()) {
                replaceRows(rows);
                loadNote.setText(rows.stream().allMatch(Drive::complete)
                        ? "Select a physical drive to inspect its partitions. Erase is disabled."
                        : "Showing the disk information Windows returned. Some partition layouts are incomplete.");
            } else {
                finishUnavailable();
            }
        });
        task.setOnFailed(e -> {
            setLoading(false);
            finishUnavailable();
        });
        Thread worker = new Thread(task, "aegis-drive-review-read");
        worker.setDaemon(true);
        worker.start();
    }

    void acceptQuickSnapshot(List<Drive> rows) {
        if (!loading || rows.isEmpty()) return;
        if (!table.getItems().equals(rows)) replaceRows(rows);
        loadNote.setText("Drives found. Loading full partition details from Windows\u2026");
    }

    private void setLoading(boolean value) {
        loading = value;
        refresh.setDisable(value);
        spinner.setVisible(value);
        table.setPlaceholder(value ? label("Finding physical drives\u2026", 13, MUTED, true)
                : label("No disk information available.", 12, MUTED, false));
        if (value) loadNote.setText("Finding physical drives\u2026");
    }

    private void finishUnavailable() {
        loadNote.setText(table.getItems().isEmpty()
                ? "No disk information is available. Select Refresh to try again."
                : "Full partition details are unavailable. Showing the devices Aegis already found.");
        table.refresh();
        show(table.getSelectionModel().getSelectedItem());
    }

    private void replaceRows(List<Drive> rows) {
        Drive previous = table.getSelectionModel().getSelectedItem();
        table.getSelectionModel().clearSelection();
        table.getItems().setAll(rows);
        if (previous != null) {
            rows.stream().filter(d -> d.number() == previous.number() && d.bytes() == previous.bytes()
                    && d.model().equalsIgnoreCase(previous.model())).findFirst()
                    .ifPresent(d -> table.getSelectionModel().select(d));
        }
        show(table.getSelectionModel().getSelectedItem());
    }

    private void layoutWorkspace(boolean narrow) {
        if (!workspace.getChildren().isEmpty() && workspace.getChildren().get(0) instanceof Pane previous) {
            previous.getChildren().clear();
        }
        compact = narrow;
        if (narrow) {
            inspector.setMaxWidth(Double.MAX_VALUE);
            workspace.getChildren().setAll(new VBox(12, main, inspector));
        } else {
            inspector.setPrefWidth(245);
            inspector.setMinWidth(205);
            inspector.setMaxWidth(245);
            HBox.setHgrow(main, Priority.ALWAYS);
            workspace.getChildren().setAll(new HBox(13, main, inspector));
        }
    }

    private void show(Drive drive) {
        partitionBox.getChildren().clear();
        inspector.getChildren().clear();
        safety.getChildren().clear();

        if (drive == null) {
            partitionBox.getChildren().addAll(label("Partitions on this disk", 15, INK, true),
                    label(loading && table.getItems().isEmpty() ? "Waiting for Windows disk information\u2026"
                            : "Select a drive to see its partitions.", 12, MUTED, false));
            inspector.getChildren().addAll(label("Selected device", 12, MUTED, true),
                    label("No drive selected", 17, INK, true));
            safety.setStyle("-fx-background-color: #eef4fb; -fx-background-radius: 6;");
            safety.getChildren().add(label("Review only. No erase action is available.", 12, BLUE, true));
            return;
        }

        boolean blocked = drive.protection() == Protection.WINDOWS;
        partitionBox.getChildren().add(label("Partitions on Disk " + drive.number(), 15, INK, true));
        List<Partition> parts = drive.partitions();
        if (drive.complete()) partitionBox.getChildren().add(partitionMap(drive.bytes(), parts));
        else partitionBox.getChildren().add(label(loading
                ? "Loading full partition details\u2026"
                : "Full partition layout could not be verified. Known entries are shown.", 12, MUTED, false));
        if (!parts.isEmpty()) partitionBox.getChildren().add(partitionTable(parts));
        else partitionBox.getChildren().add(label("No partition details reported.", 12, MUTED, false));

        GridPane facts = new GridPane();
        facts.setHgap(8); facts.setVgap(8);
        cols(facts, 45, 55);
        fact(facts, 0, "Physical disk", "Disk " + drive.number());
        fact(facts, 1, "Connection", drive.bus());
        fact(facts, 2, "Capacity", size(drive.bytes()));
        fact(facts, 3, "Partition style", drive.style());
        fact(facts, 4, "Serial suffix", drive.idSuffix());
        fact(facts, 5, "Windows disk", blocked ? "Yes" : drive.protection() == Protection.UNKNOWN ? "Unknown" : "Not reported");
        fact(facts, 6, "Device state", Boolean.TRUE.equals(drive.offline()) ? "Offline"
                : Boolean.TRUE.equals(drive.readOnly()) ? "Read-only (Windows)" : drive.offline() == null ? "Unknown" : "Online");
        inspector.getChildren().addAll(label("Selected device", 12, MUTED, true),
                label(drive.model(), 18, INK, true),
                blocked ? pill("SYSTEM DISK", RED, "#fae7e3") : pill("PHYSICAL DRIVE", BLUE, "#e6effb"),
                new Separator(), facts, new Separator(), label("Safety status", 12, MUTED, true),
                label(blocked ? "Blocked: this disk contains Windows or system partitions."
                        : "Read-only review. No erase action is available.", 13, blocked ? RED : INK, true));

        safety.setStyle("-fx-background-color: " + (blocked ? "#fbefed" : "#eef4fb") + "; -fx-background-radius: 6;");
        safety.getChildren().addAll(label(blocked ? "Windows disk blocked" : "Scope: whole physical disk",
                        13, blocked ? RED : BLUE, true),
                label(blocked ? "Every partition on this system disk is protected here."
                        : "A whole-drive operation would include all partitions, even those without a drive letter.",
                        12, MUTED, false));
    }

    private static GridPane partitionTable(List<Partition> parts) {
        GridPane g = new GridPane();
        g.setHgap(7);
        cols(g, 10, 50, 19, 21);
        String[] headers = {"#", "Partition or space", "File system", "Size"};
        for (int i = 0; i < 4; i++) g.add(label(headers[i], 11, MUTED, true), i, 0);
        for (int i = 0, index = 0; i < parts.size(); i++) {
            Partition part = parts.get(i);
            String ink = part.gap() ? "#637b91" : PALETTE[index++ % PALETTE.length];
            String[] values = {part.number(), part.name(), part.fileSystem(), size(part.size())};
            for (int c = 0; c < 4; c++) {
                Label v = label(values[c], 12, c == 0 ? ink : INK, c == 0);
                GridPane.setMargin(v, new Insets(4, 1, 3, 0));
                g.add(v, c, i + 1);
            }
        }
        return g;
    }

    private static Pane partitionMap(long bytes, List<Partition> parts) {
        Pane map = new Pane();
        map.setId("drive-review-partition-map");
        map.setMinHeight(20); map.setPrefHeight(20);
        for (int i = 0, index = 0; i < parts.size(); i++) {
            Partition p = parts.get(i);
            Rectangle band = new Rectangle(0, 20, Color.web(p.gap() ? GAP : PALETTE[index++ % PALETTE.length]));
            band.xProperty().bind(map.widthProperty().multiply((double) p.offset() / bytes));
            band.widthProperty().bind(map.widthProperty().multiply((double) p.size() / bytes));
            Tooltip.install(band, new Tooltip(p.name() + " \u00b7 " + size(p.size())));
            map.getChildren().add(band);
        }
        return map;
    }

    private static TableColumn<Drive,String> column(String title, int width, int min, Function<Drive,String> cell) {
        TableColumn<Drive,String> c = new TableColumn<>(title);
        c.setPrefWidth(width);c.setMinWidth(min);
        c.setCellValueFactory(v -> new ReadOnlyObjectWrapper<>(cell.apply(v.getValue())));
        c.setSortable(false);
        return c;
    }

    private static void cols(GridPane grid, double... percent) {
        for (double p : percent) {
            ColumnConstraints c = new ColumnConstraints();
            c.setPercentWidth(p);
            grid.getColumnConstraints().add(c);
        }
    }

    private static void fact(GridPane g,int row,String key,String value) {
        g.add(label(key,11,MUTED,true),0,row);
        g.add(label(value,12,INK,true),1,row);
    }

    private static Label label(String s,int px,String color,boolean strong) {
        Label x = new Label(s == null ? "Unknown" : s);
        x.setMinWidth(0);
        x.setWrapText(true);
        x.setTextAlignment(TextAlignment.LEFT);
        x.setStyle("-fx-font-size: " + px + "px; -fx-text-fill: " + color + "; -fx-font-weight: "
                + (strong ? "bold" : "normal") + ";");
        return x;
    }

    private static Label pill(String s,String color,String bg) {
        Label x = label(s,11,color,true);
        x.setStyle(x.getStyle()+"-fx-background-color: "+bg+"; -fx-background-radius: 5; -fx-padding: 3 7;");
        return x;
    }

    private static void panel(Region box,String bg,int pad) {
        box.setPadding(new Insets(pad));
        box.setStyle("-fx-background-color: "+bg+"; -fx-border-color:#dbe4ee; -fx-border-radius:7; -fx-background-radius:7;");
    }

    private static Button action(String s,AegisDesign.Mark mark) {
        Button b = new Button(s,AegisDesign.vector(mark));
        b.setGraphicTextGap(7);
        b.getStyleClass().addAll("aegis-action","aegis-scan-action","aegis-quiet");
        return b;
    }

    private static String size(long bytes) {
        if (bytes <= 0) return "Unknown";
        if (bytes >= 1L << 30) return String.format(Locale.ROOT, "%.1f GiB", bytes / (double)(1L << 30));
        if (bytes >= 1L << 20) return String.format(Locale.ROOT, "%.1f MiB", bytes / (double)(1L << 20));
        if (bytes >= 1024) return String.format(Locale.ROOT, "%.1f KiB", bytes / 1024.0);
        return bytes + " B";
    }
}
