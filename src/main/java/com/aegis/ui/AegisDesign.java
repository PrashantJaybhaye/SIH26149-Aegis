package com.aegis.ui;

import java.util.Locale;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ContentDisplay;
import javafx.scene.layout.Pane;
import javafx.scene.shape.SVGPath;


final class AegisDesign {
    private AegisDesign() {}

    enum Mark {
        ADD("M8 2v12 M2 8h12"),
        BOOK("M1.5 3.5C4 2.5 6.5 3 8 4.5C9.5 3 12 2.5 14.5 3.5V12.8C12 12 9.5 12.5 8 14C6.5 12.5 4 12 1.5 12.8Z M8 4.5V14"),
        CHEVRON("M4 6.5L8 10.5 12 6.5"),
        SHIELD("M8 2 14 4.5v3.6c0 3.1-2.5 5-6 6.6-3.5-1.6-6-3.5-6-6.6V4.5Z M5.5 8l1.7 1.7 3.2-3.3"),
        DRIVE("M3 4h10l2 5v3a1 1 0 0 1-1 1H2a1 1 0 0 1-1-1V9l2-5Z M1 9h14 M4 11h.01"),
        SEARCH("M7 2a5 5 0 1 0 0 10a5 5 0 1 0 0-10Z M11 11l3 3"),
        BACK("M13 8H3m4-4L3 8l4 4"),
        HOME("M2 7 8 2l6 5v6H2Z M6 13V9h4v4"),
        FOLDER("M1.5 5V3.5h4l1.5 2h7.5v7h-13Z"),
        DOC("M4 1.5h5l3 3v10H4Z M9 1.5v3h3 M6 8h4 M6 11h4"),
        EXPORT("M8 1v9 M5 7l3 3 3-3 M2 11v3h12v-3"),
        REFRESH("M13 5a5.5 5.5 0 1 0 0 6 M13 2v3h-3"),
        GRID("M2 2h4v4H2Z M10 2h4v4h-4Z M2 10h4v4H2Z M10 10h4v4h-4Z"),
        LIST("M5 3h9 M5 8h9 M5 13h9 M2 3h.01 M2 8h.01 M2 13h.01"),
        COPY("M6 5h7v9H6Z M3 11H2V2h7v1"),
        CHECK("M2.5 8l3.5 3.5L13.5 4"),
        MINUS("M3 8h10"),
        ERASE("M2 9l6-6a1 1 0 0 1 1.5 0l4 4a1 1 0 0 1 0 1.5l-5 5H6Z M6 6l6 6 M8.5 13.5h6"),
        LOCK("M4 7h8v7H4Z M6 7V5a2 2 0 0 1 4 0v2"),
        PAUSE("M5 3v10 M11 3v10"),
        PLAY("M5 3l8 5-8 5Z"),
        LINK("M6 9l4-4 M5 6H4a2.5 2.5 0 0 0 0 5h3 M11 10h1a2.5 2.5 0 0 0 0-5H9"),
        IMAGE("M2 2.5h12v11H2Z M3 12l4-4 2 2 2-3 2 3 M5 5h.01"),
        FILM("M2 3h12v10H2Z M5 3v10 M11 3v10 M2 6h3 M11 6h3 M2 10h3 M11 10h3"),
        AUDIO("M6 12V4l7-2v8 M6 11a2 2 0 1 1-2-1 2 2 0 0 1 2 1Z M13 9a2 2 0 1 1-2-1 2 2 0 0 1 2 1Z"),
        ARCHIVE("M2 3h12v3H2Z M3 6h10v7H3Z M6 8h4"),
        MENU("M3 4h10 M3 8h10 M3 12h10");

        final String path;
        Mark(String path){this.path=path;}
    }

    static Node vector(Mark icon) {
        SVGPath path = new SVGPath();
        path.setContent(icon.path);
        path.getStyleClass().add("aegis-vector");
        path.setMouseTransparent(true);
        Pane frame = new Pane(path);
        frame.setMinSize(16,16);
        frame.setPrefSize(16,16);
        frame.setMaxSize(16,16);
        frame.setMouseTransparent(true);
        return frame;
    }

    static void heading(Label label) {
        label.setStyle("");
        label.getStyleClass().add("aegis-heading");
        label.setWrapText(true);
    }

    static void supporting(Label label) {
        label.setStyle("");
        label.getStyleClass().add("aegis-supporting");
        label.setWrapText(true);
    }

    static void section(Label label) {
        label.setStyle("");
        label.getStyleClass().add("aegis-section");
        label.setWrapText(true);
    }

    static void decorate(Node node) {
        if (node == null) return;
        if (node instanceof Button b) decorateButton(b);
        if (node instanceof ScrollPane scroll) decorate(scroll.getContent());
        else if (node instanceof Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) decorate(child);
        }
    }

    private static void decorateButton(Button b) {
        if (b.getProperties().containsKey("aegis-action") || b.getStyleClass().contains("aegis-nav")) return;
        String raw=b.getText();
        if (raw == null || raw.isBlank()) return;
        String text=raw.replaceFirst("^[^\\p{L}\\p{N}]+", "");
        String key=text.toLowerCase(Locale.ROOT);
        Mark mark=null;
        String variant="quiet";
        if (key.startsWith("attach")) {mark=Mark.ADD;}
        else if (key.equals("start evidence carving")) {mark=Mark.SEARCH;variant="primary";}
        else if (key.equals("cancel")) {mark=Mark.BACK;}
        else if (key.equals("sample disk")) {mark=Mark.DRIVE;variant="primary";}
        else if (key.equals("review found items") || key.startsWith("search for lost")) {mark=Mark.SEARCH;variant="primary";}
        else if (key.startsWith("recover selected")) {mark=Mark.EXPORT;variant="primary";}
        else if (key.startsWith("recover all")) {mark=Mark.EXPORT;}
        else if (key.startsWith("back to")) {mark=Mark.BACK;}
        else if (key.startsWith("return to")) {mark=Mark.HOME;}
        else if (key.startsWith("browse") || key.contains("explorer") || key.contains("reports folder") || key.startsWith("open folder")) {mark=Mark.FOLDER;}
        else if (key.startsWith("refresh") || key.startsWith("re-verify")) {mark=Mark.REFRESH;}
        else if (key.startsWith("copy")) {mark=Mark.COPY;}
        else if (key.startsWith("select all")) {mark=Mark.CHECK;}
        else if (key.startsWith("deselect all")) {mark=Mark.MINUS;}
        else if (key.contains("erase selected") || key.startsWith("irreversibly destroy")) {mark=Mark.ERASE;variant="danger";}
        else if (key.contains("physical wiping disabled")) {mark=Mark.LOCK;}
        else if (key.contains("ledger")) {mark=Mark.LINK;}
        else if (key.contains("certificate") || key.contains("audit report")) {mark=Mark.DOC;}
        else if (key.equals("gallery view")) {mark=Mark.GRID;}
        else if (key.equals("table view")) {mark=Mark.LIST;}
        else if (key.equals("pictures")) {mark=Mark.IMAGE;}
        else if (key.equals("videos")) {mark=Mark.FILM;}
        else if (key.equals("audio")) {mark=Mark.AUDIO;}
        else if (key.equals("documents")) {mark=Mark.DOC;}
        else if (key.equals("archives")) {mark=Mark.ARCHIVE;}
        if (mark == null) return;
        b.getProperties().put("aegis-action", Boolean.TRUE);
        b.setText(text);
        b.setAccessibleText(text);
        b.setGraphic(vector(mark));
        b.setGraphicTextGap(7);
        b.setContentDisplay(ContentDisplay.LEFT);
        b.setStyle("");
        b.getStyleClass().addAll("aegis-action","aegis-"+variant);
        Mark initial=mark;
        if (initial==Mark.GRID || initial==Mark.LIST) b.textProperty().addListener((obs,old,value)->{
            String clean=value.replaceFirst("^[^\\p{L}\\p{N}]+", "");
            b.setGraphic(vector(clean.toLowerCase(Locale.ROOT).contains("table") ? Mark.LIST : Mark.GRID));
            if(!clean.equals(value)) b.setText(clean);
            b.setAccessibleText(clean);
        });
    }
}
