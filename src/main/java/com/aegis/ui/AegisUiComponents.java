package com.aegis.ui;

import javafx.application.Platform;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.scene.shape.FillRule;
import javafx.stage.Stage;

/**
 * High-fidelity vector graphics, responsive components, and real-time oscilloscopes for AEGIS.
 * All icons and visual cues are rendered via vector geometry on anti-aliased JavaFX Canvases.
 */
public class AegisUiComponents {

    // Precise SVG path definitions for the AEGIS application emblem
    public static final String APP_ICON_PATH_1 = "M 290.1 32.8 L 217.2 105.6 L 290.1 105.6 Z";
    public static final String APP_ICON_PATH_2 = "M 485.4 195.6 L 476.1 190.9 L 380.0 190.9 L 361.4 158.4 L 344.4 139.8 L 333.5 132.0 L 308.7 121.2 L 206.4 119.6 L 203.3 116.5 L 203.3 29.7 L 76.2 159.9 L 59.2 183.2 L 46.8 208.0 L 35.9 251.4 L 34.4 296.3 L 178.5 156.8 L 180.0 158.4 L 178.5 183.2 L 104.1 256.0 L 79.3 294.8 L 65.4 339.7 L 63.8 403.2 L 274.6 198.6 L 294.8 189.4 L 356.8 189.4 L 363.0 192.5 L 367.6 200.2 L 366.0 243.6 L 363.0 245.2 L 322.7 208.0 L 311.8 203.3 L 301.0 203.3 L 282.4 215.7 L 166.1 330.4 L 149.0 353.7 L 136.6 376.9 L 125.8 406.4 L 121.2 428.0 L 119.6 485.4 L 239.0 370.7 L 327.3 370.7 L 333.5 375.4 L 336.6 381.6 L 336.6 386.2 L 328.8 400.2 L 381.6 398.6 L 392.4 392.4 L 400.2 383.1 L 443.6 301.0 L 404.8 313.4 L 299.4 311.8 L 339.7 273.0 L 358.3 265.3 L 420.3 265.3 L 431.2 274.6 L 445.1 297.8 L 488.5 209.5 L 488.5 201.8 Z";

    /**
     * Renders modern window controls (Close, Minimize, Zoom/Maximize).
     */
    public static Node createWindowControls(Stage stage) {
        return createWindowControls(stage, null);
    }

    public static Node createWindowControls(Stage stage, Runnable onMaximizeToggle) {
        HBox box = new HBox(8);
        box.setAlignment(Pos.CENTER_LEFT);
        box.setPadding(new Insets(0, 6, 0, 0));

        final double dotSize = 13.5;

        // 1. Red Close Button
        Node redBtn = createVectorTrafficDot(dotSize, "CLOSE", "#ff5f56", "#e0443e", "#4a0002", () -> {
            Platform.exit();
            System.exit(0);
        });
        Tooltip.install(redBtn, new Tooltip("Close Window"));

        // 2. Yellow Minimize Button
        Node yellowBtn = createVectorTrafficDot(dotSize, "MINIMIZE", "#ffbd2e", "#dea123", "#523600", () -> {
            if (stage != null) stage.setIconified(true);
        });
        Tooltip.install(yellowBtn, new Tooltip("Minimize Window"));

        // 3. Green Zoom/Maximize Button
        Node greenBtn = createVectorTrafficDot(dotSize, "ZOOM", "#27c93f", "#1aab29", "#003800", () -> {
            if (onMaximizeToggle != null) {
                onMaximizeToggle.run();
            } else if (stage != null) {
                stage.setMaximized(!stage.isMaximized());
            }
        });
        Tooltip.install(greenBtn, new Tooltip("Zoom / Maximize"));

        box.getChildren().addAll(redBtn, yellowBtn, greenBtn);
        return box;
    }

    private static Node createVectorTrafficDot(double size, String type, String fillHex, String strokeHex, String glyphHex, Runnable onClick) {
        Canvas canvas = new Canvas(size, size);
        GraphicsContext gc = canvas.getGraphicsContext2D();

        SimpleBooleanProperty isHovered = new SimpleBooleanProperty(false);

        Runnable redraw = () -> {
            gc.clearRect(0, 0, size, size);
            double r = (size - 1.2) / 2.0;
            double cx = size / 2.0;
            double cy = size / 2.0;

            gc.setFill(Color.web(fillHex));
            gc.fillOval(cx - r, cy - r, r * 2, r * 2);

            gc.setStroke(Color.web(strokeHex));
            gc.setLineWidth(0.85);
            gc.strokeOval(cx - r, cy - r, r * 2, r * 2);

            double opacity = isHovered.get() ? 1.0 : 0.55;
            gc.setStroke(Color.web(glyphHex, opacity));
            gc.setFill(Color.web(glyphHex, opacity));

            switch (type) {
                case "CLOSE" -> {
                    gc.setLineWidth(1.35);
                    double d = 2.8;
                    gc.strokeLine(cx - d, cy - d, cx + d, cy + d);
                    gc.strokeLine(cx + d, cy - d, cx - d, cy + d);
                }
                case "MINIMIZE" -> {
                    gc.setLineWidth(1.45);
                    gc.strokeLine(cx - 3.2, cy, cx + 3.2, cy);
                }
                case "ZOOM" -> {
                    gc.setLineWidth(1.35);
                    gc.strokeLine(cx - 2.8, cy, cx + 2.8, cy);
                    gc.strokeLine(cx, cy - 2.8, cx, cy + 2.8);
                }
            }
        };

        redraw.run();

        canvas.setCursor(javafx.scene.Cursor.HAND);
        canvas.setOnMouseEntered(e -> {
            isHovered.set(true);
            redraw.run();
        });
        canvas.setOnMouseExited(e -> {
            isHovered.set(false);
            redraw.run();
        });
        canvas.setOnMouseClicked(e -> {
            if (onClick != null) onClick.run();
        });

        return canvas;
    }

    /**
     * Renders a modern sidebar toggle button with rounded hover styling.
     */
    public static Button createSidebarToggle(Runnable onToggle) {
        Button btn = new Button();
        btn.setPrefSize(28, 28);
        btn.setMinSize(28, 28);
        btn.setMaxSize(28, 28);
        btn.setCursor(javafx.scene.Cursor.HAND);

        Canvas canvas = new Canvas(16, 14);
        GraphicsContext gc = canvas.getGraphicsContext2D();

        // Outer window frame
        gc.setStroke(Color.web("#52525b"));
        gc.setLineWidth(1.2);
        gc.strokeRoundRect(0.6, 0.6, 14.8, 12.8, 3, 3);

        // Sidebar column divider
        gc.strokeLine(5.5, 0.6, 5.5, 13.4);

        // Sidebar panel tint
        gc.setFill(Color.web("#71717a", 0.35));
        gc.fillRoundRect(0.6, 0.6, 4.9, 12.8, 2, 2);

        btn.setGraphic(canvas);
        String normalStyle = "-fx-background-color: transparent; -fx-background-radius: 6px; -fx-padding: 0;";
        String hoverStyle = "-fx-background-color: rgba(0,0,0,0.06); -fx-background-radius: 6px; -fx-padding: 0;";

        btn.setStyle(normalStyle);
        btn.setOnMouseEntered(e -> btn.setStyle(hoverStyle));
        btn.setOnMouseExited(e -> btn.setStyle(normalStyle));
        btn.setOnAction(e -> {
            if (onToggle != null) onToggle.run();
        });

        return btn;
    }

    /**
     * Renders the AEGIS Brand Emblem and Typography.
     */
    public static Node createBrandLogo() {
        HBox container = new HBox(8);
        container.setAlignment(Pos.CENTER_LEFT);

        Canvas logoCanvas = new Canvas(24, 24);
        GraphicsContext gc = logoCanvas.getGraphicsContext2D();

        double iconTargetSize = 22.0;
        double scale = iconTargetSize / 512.0;
        gc.save();
        gc.translate(1.0, 1.0);
        gc.scale(scale, scale);
        gc.setFill(Color.web("#0071e3"));
        gc.setFillRule(FillRule.EVEN_ODD);
        gc.beginPath();
        gc.appendSVGPath(APP_ICON_PATH_1);
        gc.appendSVGPath(APP_ICON_PATH_2);
        gc.fill();
        gc.restore();

        HBox textAndBadge = new HBox(6);
        textAndBadge.setAlignment(Pos.CENTER_LEFT);

        Label brand = new Label("AEGIS");
        brand.setStyle("-fx-font-family: -apple-system, 'SF Pro Display', 'Segoe UI', system-ui, sans-serif; " +
                "-fx-font-size: 13.5px; -fx-font-weight: 700; -fx-text-fill: #1d1d1f; -fx-letter-spacing: 0.5px;");

        Label badge = new Label("PRO");
        badge.setStyle("-fx-font-family: -apple-system, 'SF Pro Text', 'Segoe UI', system-ui, sans-serif; " +
                "-fx-font-size: 9px; -fx-font-weight: 700; -fx-text-fill: #86868b; " +
                "-fx-background-color: #f2f2f7; -fx-background-radius: 999px; -fx-padding: 1.5 6 1.5 6;");

        textAndBadge.getChildren().addAll(brand, badge);
        container.getChildren().addAll(logoCanvas, textAndBadge);
        return container;
    }

    /**
     * Generates a high-DPI rasterized Application Icon for Stage and taskbar.
     */
    public static Image createAppIconImage(int size) {
        Canvas c = new Canvas(size, size);
        GraphicsContext gc = c.getGraphicsContext2D();

        double radius = size * 0.23;
        LinearGradient bgGrad = new LinearGradient(0, 0, 0, size, false, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.web("#007aff")),
                new Stop(1.0, Color.web("#0051ba")));
        gc.setFill(bgGrad);
        gc.fillRoundRect(0, 0, size, size, radius, radius);

        gc.setStroke(Color.color(1, 1, 1, 0.35));
        gc.setLineWidth(Math.max(1.0, size * 0.03));
        gc.strokeRoundRect(0.5, 0.5, size - 1.0, size - 1.0, radius, radius);

        double emblemSize = size * 0.62;
        double offset = (size - emblemSize) / 2.0;
        double scale = emblemSize / 512.0;

        gc.save();
        gc.translate(offset, offset);
        gc.scale(scale, scale);
        gc.setFill(Color.WHITE);
        gc.setFillRule(FillRule.EVEN_ODD);
        gc.beginPath();
        gc.appendSVGPath(APP_ICON_PATH_1);
        gc.appendSVGPath(APP_ICON_PATH_2);
        gc.fill();
        gc.restore();

        SnapshotParameters sp = new SnapshotParameters();
        sp.setFill(Color.TRANSPARENT);
        return c.snapshot(sp, null);
    }

    /**
     * Creates a large, elegant AEGIS emblem in subtle faded light grey for empty states.
     */
    public static Node createFadedAegisEmblem(double size) {
        Canvas c = new Canvas(size, size);
        GraphicsContext gc = c.getGraphicsContext2D();

        double scale = size / 512.0;
        gc.save();
        gc.scale(scale, scale);
        gc.setFill(Color.web("#cbd5e1"));
        gc.setFillRule(FillRule.EVEN_ODD);
        gc.beginPath();
        gc.appendSVGPath(APP_ICON_PATH_1);
        gc.appendSVGPath(APP_ICON_PATH_2);
        gc.fill();
        gc.restore();
        c.setOpacity(0.55);
        return c;
    }

    public static Node createVectorBookIcon(double size) {
        Canvas c = new Canvas(size, size);
        GraphicsContext gc = c.getGraphicsContext2D();
        gc.setStroke(Color.web("#52525b"));
        gc.setLineWidth(1.4);
        gc.strokeArc(1.5, 2.5, size * 0.45, size * 0.7, 45, 120, javafx.scene.shape.ArcType.OPEN);
        gc.strokeArc(size * 0.5, 2.5, size * 0.45, size * 0.7, 15, 120, javafx.scene.shape.ArcType.OPEN);
        gc.strokeLine(size * 0.5, 3.5, size * 0.5, size - 2.5);
        gc.strokeLine(1.5, size - 2.5, size * 0.5, size - 1.5);
        gc.strokeLine(size * 0.5, size - 1.5, size - 1.5, size - 2.5);
        return c;
    }

    public static Node createVectorHardDriveIcon(double size) {
        Canvas c = new Canvas(size, size);
        GraphicsContext gc = c.getGraphicsContext2D();
        gc.setFill(Color.web("#f1f5f9"));
        gc.fillRoundRect(1.5, 3, size - 3, size - 6, 3, 3);
        gc.setStroke(Color.web("#475569"));
        gc.setLineWidth(1.3);
        gc.strokeRoundRect(1.5, 3, size - 3, size - 6, 3, 3);
        gc.setStroke(Color.web("#94a3b8"));
        gc.setLineWidth(1.0);
        gc.strokeLine(4, size - 6, size - 4, size - 6);
        gc.setFill(Color.web("#0071e3"));
        gc.fillOval(size - 6.5, 5, 2.8, 2.8);
        return c;
    }

    public static Node createVectorMagnifierIcon(double size) {
        Canvas c = new Canvas(size, size);
        GraphicsContext gc = c.getGraphicsContext2D();
        gc.setStroke(Color.web("#0071e3"));
        gc.setLineWidth(1.6);
        gc.strokeOval(2, 2, size * 0.58, size * 0.58);
        gc.setFill(Color.web("#e0f2fe", 0.6));
        gc.fillOval(2.8, 2.8, size * 0.58 - 1.6, size * 0.58 - 1.6);
        gc.setStroke(Color.web("#475569"));
        gc.setLineWidth(2.2);
        gc.strokeLine(size * 0.58, size * 0.58, size - 2, size - 2);
        return c;
    }

    public static Node createHeaderShield(double size) {
        Canvas c = new Canvas(size, size);
        GraphicsContext gc = c.getGraphicsContext2D();
        gc.setStroke(Color.web("#16a34a"));
        gc.setLineWidth(1.3);
        gc.beginPath();
        gc.moveTo(size * 0.5, 1.2);
        gc.lineTo(size - 2.0, 3.2);
        gc.lineTo(size - 2.0, size * 0.55);
        gc.quadraticCurveTo(size - 2.0, size - 1.5, size * 0.5, size - 0.8);
        gc.quadraticCurveTo(2.0, size - 1.5, 2.0, size * 0.55);
        gc.lineTo(2.0, 3.2);
        gc.closePath();
        gc.stroke();

        gc.setStroke(Color.web("#16a34a"));
        gc.setLineWidth(1.2);
        gc.strokeLine(size * 0.30, size * 0.52, size * 0.44, size * 0.68);
        gc.strokeLine(size * 0.44, size * 0.68, size * 0.72, size * 0.36);
        return c;
    }

    public static Node createSystemLockBadge(double size) {
        Canvas c = new Canvas(size, size);
        GraphicsContext gc = c.getGraphicsContext2D();
        gc.setFill(Color.web("#e2e8f0"));
        gc.fillOval(1.0, 1.0, size - 2.0, size - 2.0);

        gc.setStroke(Color.web("#475569"));
        gc.setLineWidth(1.3);
        gc.strokeArc(size * 0.32, size * 0.22, size * 0.36, size * 0.32, 0, 180, javafx.scene.shape.ArcType.OPEN);

        gc.setFill(Color.web("#475569"));
        gc.fillRoundRect(size * 0.26, size * 0.44, size * 0.48, size * 0.36, 1.5, 1.5);
        return c;
    }

    public static Node createVaultBadge(double size) {
        Canvas c = new Canvas(size, size);
        GraphicsContext gc = c.getGraphicsContext2D();
        gc.setStroke(Color.web("#16a34a"));
        gc.setLineWidth(1.1);
        gc.beginPath();
        gc.moveTo(size * 0.5, 1.2);
        gc.lineTo(size - 2.0, 3.0);
        gc.lineTo(size - 2.0, size * 0.55);
        gc.quadraticCurveTo(size - 2.0, size - 1.5, size * 0.5, size - 0.8);
        gc.quadraticCurveTo(2.0, size - 1.5, 2.0, size * 0.55);
        gc.lineTo(2.0, 3.0);
        gc.closePath();
        gc.stroke();

        gc.setStroke(Color.web("#16a34a"));
        gc.setLineWidth(1.1);
        gc.strokeLine(size * 0.30, size * 0.52, size * 0.44, size * 0.68);
        gc.strokeLine(size * 0.44, size * 0.68, size * 0.72, size * 0.36);
        return c;
    }

    public static Node createVectorShieldIcon(double size) {
        Canvas c = new Canvas(size, size);
        GraphicsContext gc = c.getGraphicsContext2D();
        gc.setFill(Color.web("#f0fdf4"));
        gc.setStroke(Color.web("#16a34a"));
        gc.setLineWidth(1.4);
        gc.beginPath();
        gc.moveTo(size * 0.5, 1.5);
        gc.lineTo(size - 2.5, 3.5);
        gc.lineTo(size - 2.5, size * 0.55);
        gc.quadraticCurveTo(size - 2.5, size - 2, size * 0.5, size - 1);
        gc.quadraticCurveTo(2.5, size - 2, 2.5, size * 0.55);
        gc.lineTo(2.5, 3.5);
        gc.closePath();
        gc.fill();
        gc.stroke();

        gc.setStroke(Color.web("#16a34a"));
        gc.setLineWidth(1.4);
        gc.strokeLine(size * 0.32, size * 0.48, size * 0.46, size * 0.63);
        gc.strokeLine(size * 0.46, size * 0.63, size * 0.70, size * 0.35);
        return c;
    }

    public static Node createVectorEraserIcon(double size) {
        Canvas c = new Canvas(size, size);
        GraphicsContext gc = c.getGraphicsContext2D();
        gc.setStroke(Color.web("#475569"));
        gc.setLineWidth(1.4);
        gc.strokeOval(2, size - 6, 4.5, 4.5);
        gc.strokeOval(size - 6.5, size - 6, 4.5, 4.5);
        gc.strokeLine(5, size - 4, size - 3, 3);
        gc.strokeLine(size - 5, size - 4, 3, 3);
        return c;
    }

    public static Node createVectorCertificateIcon(double size) {
        Canvas c = new Canvas(size, size);
        GraphicsContext gc = c.getGraphicsContext2D();
        gc.setFill(Color.web("#fffbeb"));
        gc.fillRoundRect(2, 1.5, size - 4, size - 3, 2, 2);
        gc.setStroke(Color.web("#d97706"));
        gc.setLineWidth(1.2);
        gc.strokeRoundRect(2, 1.5, size - 4, size - 3, 2, 2);
        gc.setStroke(Color.web("#b45309"));
        gc.setLineWidth(1.0);
        gc.strokeLine(4.5, 5, size - 4.5, 5);
        gc.strokeLine(4.5, 8, size - 4.5, 8);
        gc.strokeLine(4.5, 11, size * 0.65, 11);
        gc.setFill(Color.web("#f59e0b"));
        gc.fillOval(size - 6.5, size - 6.5, 4.5, 4.5);
        return c;
    }

    public static Node createVectorBlockchainIcon(double size) {
        Canvas c = new Canvas(size, size);
        GraphicsContext gc = c.getGraphicsContext2D();
        gc.setStroke(Color.web("#0284c7"));
        gc.setLineWidth(1.5);
        gc.strokeRoundRect(1.5, 4.5, size * 0.45, size * 0.5, 3, 3);
        gc.strokeRoundRect(size * 0.5, 4.5, size * 0.45, size * 0.5, 3, 3);
        gc.setStroke(Color.web("#38bdf8"));
        gc.strokeLine(size * 0.35, size * 0.5, size * 0.65, size * 0.5);
        return c;
    }

    public static Button createVectorChevronButton(boolean isDown, Runnable onToggle) {
        Button btn = new Button();
        btn.setFocusTraversable(false);
        btn.getStyleClass().add("chevron-button");
        final double size = 11.0;

        Node normalIcon = drawChevronCanvas(isDown, size, Color.web("#64748b"));
        Node hoverIcon = drawChevronCanvas(isDown, size, Color.web("#1e293b")); // Dark grey / black

        btn.setGraphic(normalIcon);
        btn.setStyle("-fx-background-color: transparent; -fx-border-color: transparent; -fx-border-width: 0; " +
                "-fx-focus-color: transparent; -fx-faint-focus: transparent; -fx-padding: 3; -fx-cursor: hand; -fx-background-radius: 999;");

        btn.setOnMouseEntered(e -> {
            btn.setGraphic(hoverIcon);
            btn.setStyle("-fx-background-color: rgba(0, 0, 0, 0.07); -fx-border-color: transparent; -fx-border-width: 0; " +
                    "-fx-focus-color: transparent; -fx-faint-focus: transparent; -fx-padding: 3; -fx-cursor: hand; -fx-background-radius: 999;");
        });
        btn.setOnMouseExited(e -> {
            btn.setGraphic(normalIcon);
            btn.setStyle("-fx-background-color: transparent; -fx-border-color: transparent; -fx-border-width: 0; " +
                    "-fx-focus-color: transparent; -fx-faint-focus: transparent; -fx-padding: 3; -fx-cursor: hand; -fx-background-radius: 999;");
        });
        btn.setOnMousePressed(e -> {
            btn.setStyle("-fx-background-color: rgba(0, 0, 0, 0.14); -fx-border-color: transparent; -fx-border-width: 0; " +
                    "-fx-focus-color: transparent; -fx-faint-focus: transparent; -fx-padding: 3; -fx-cursor: hand; -fx-background-radius: 999;");
        });
        btn.setOnMouseReleased(e -> {
            btn.setStyle("-fx-background-color: rgba(0, 0, 0, 0.07); -fx-border-color: transparent; -fx-border-width: 0; " +
                    "-fx-focus-color: transparent; -fx-faint-focus: transparent; -fx-padding: 3; -fx-cursor: hand; -fx-background-radius: 999;");
        });

        if (onToggle != null) {
            btn.setOnAction(e -> {
                e.consume();
                onToggle.run();
            });
        }
        return btn;
    }

    private static Canvas drawChevronCanvas(boolean isDown, double size, Color strokeColor) {
        Canvas canvas = new Canvas(size, size);
        GraphicsContext gc = canvas.getGraphicsContext2D();
        gc.setStroke(strokeColor);
        gc.setLineWidth(1.65);
        gc.setLineCap(javafx.scene.shape.StrokeLineCap.ROUND);
        gc.setLineJoin(javafx.scene.shape.StrokeLineJoin.ROUND);

        if (isDown) {
            double x1 = size * 0.25;
            double y1 = size * 0.38;
            double x2 = size * 0.50;
            double y2 = size * 0.64;
            double x3 = size * 0.75;
            double y3 = size * 0.38;
            gc.strokeLine(x1, y1, x2, y2);
            gc.strokeLine(x2, y2, x3, y3);
        } else {
            double x1 = size * 0.38;
            double y1 = size * 0.25;
            double x2 = size * 0.64;
            double y2 = size * 0.50;
            double x3 = size * 0.38;
            double y3 = size * 0.75;
            gc.strokeLine(x1, y1, x2, y2);
            gc.strokeLine(x2, y2, x3, y3);
        }
        return canvas;
    }

    public static Node createVectorHardwareDiskRowIcon() {
        Canvas c = new Canvas(24, 14);
        GraphicsContext gc = c.getGraphicsContext2D();
        LinearGradient g = new LinearGradient(0, 0, 0, 14, false, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#475569")),
                new Stop(1, Color.web("#1e293b")));
        gc.setFill(g);
        gc.fillRoundRect(0.5, 1.5, 23, 11, 2.5, 2.5);

        gc.setStroke(Color.web("#64748b"));
        gc.setLineWidth(0.7);
        gc.strokeRoundRect(0.5, 1.5, 23, 11, 2.5, 2.5);

        gc.setFill(Color.web("#22c55e"));
        gc.fillOval(3.5, 5, 4, 4);
        gc.setFill(Color.color(0.13, 0.77, 0.36, 0.4));
        gc.fillOval(2, 3.5, 7, 7);
        return c;
    }

    public static Node createVectorWindowsLogoIcon() {
        Canvas c = new Canvas(15, 15);
        GraphicsContext gc = c.getGraphicsContext2D();
        gc.setFill(Color.web("#0078d4"));
        double gap = 1.8;
        double s = 5.8;
        gc.fillRect(0.8, 0.8, s, s);
        gc.fillRect(0.8 + s + gap, 0.8, s, s);
        gc.fillRect(0.8, 0.8 + s + gap, s, s);
        gc.fillRect(0.8 + s + gap, 0.8 + s + gap, s, s);
        return c;
    }

    public static Node createVectorFolderIcon(double size) {
        Canvas c = new Canvas(size, size);
        GraphicsContext gc = c.getGraphicsContext2D();
        gc.setFill(Color.web("#f59e0b"));
        gc.fillRoundRect(1.5, 2, size * 0.45, 4, 1.5, 1.5);
        gc.setFill(Color.web("#fbbf24"));
        gc.fillRoundRect(1.5, 4.5, size - 3, size - 6, 2, 2);
        gc.setStroke(Color.web("#d97706"));
        gc.setLineWidth(0.8);
        gc.strokeRoundRect(1.5, 4.5, size - 3, size - 6, 2, 2);
        return c;
    }

    public static Node createVectorCategoryIcon(String cat, double size) {
        Canvas c = new Canvas(size, size);
        GraphicsContext gc = c.getGraphicsContext2D();
        switch (cat) {
            case "PICTURES" -> {
                gc.setFill(Color.web("#0284c7"));
                gc.fillRoundRect(1.5, 1.5, size - 3, size - 3, 2, 2);
                gc.setFill(Color.web("#38bdf8"));
                gc.fillOval(size * 0.65, size * 0.25, size * 0.2, size * 0.2);
                gc.setFill(Color.WHITE);
                double[] px = {1.5, size * 0.4, size * 0.65, size - 1.5, size - 1.5, 1.5};
                double[] py = {size - 1.5, size * 0.55, size * 0.7, size * 0.45, size - 1.5, size - 1.5};
                gc.fillPolygon(px, py, 6);
            }
            case "VIDEOS" -> {
                gc.setFill(Color.web("#ea580c"));
                gc.fillRoundRect(1.5, 1.5, size - 3, size - 3, 2, 2);
                gc.setFill(Color.WHITE);
                double[] vx = {size * 0.35, size * 0.35, size * 0.75};
                double[] vy = {size * 0.25, size * 0.75, size * 0.5};
                gc.fillPolygon(vx, vy, 3);
            }
            case "AUDIO" -> {
                gc.setFill(Color.web("#0d9488"));
                gc.fillRoundRect(1.5, 1.5, size - 3, size - 3, 2, 2);
                gc.setFill(Color.WHITE);
                gc.fillOval(size * 0.25, size * 0.6, size * 0.25, size * 0.25);
                gc.fillOval(size * 0.6, size * 0.5, size * 0.25, size * 0.25);
                gc.fillRect(size * 0.43, size * 0.25, 2, size * 0.45);
                gc.fillRect(size * 0.78, size * 0.2, 2, size * 0.45);
                gc.fillRect(size * 0.43, size * 0.2, size * 0.37, 2.5);
            }
            case "DOCUMENTS" -> {
                gc.setFill(Color.web("#e11d48"));
                gc.fillRoundRect(2, 1.5, size - 4, size - 3, 2, 2);
                gc.setStroke(Color.WHITE);
                gc.setLineWidth(1.2);
                gc.strokeLine(4.5, size * 0.4, size - 4.5, size * 0.4);
                gc.strokeLine(4.5, size * 0.6, size - 4.5, size * 0.6);
                gc.strokeLine(4.5, size * 0.8, size * 0.65, size * 0.8);
            }
            case "ARCHIVES" -> {
                gc.setFill(Color.web("#9333ea"));
                gc.fillRoundRect(1.5, 1.5, size - 3, size - 3, 2, 2);
                gc.setStroke(Color.WHITE);
                gc.setLineWidth(1.2);
                gc.strokeLine(size * 0.5, 1.5, size * 0.5, size - 1.5);
                gc.setFill(Color.web("#fef08a"));
                gc.fillRect(size * 0.35, size * 0.45, size * 0.3, size * 0.25);
            }
            default -> {
                gc.setFill(Color.web("#64748b"));
                gc.fillOval(2, 2, size - 4, size - 4);
                gc.setFill(Color.WHITE);
                gc.fillOval(size * 0.35, size * 0.35, size * 0.3, size * 0.3);
            }
        }
        return c;
    }

    public static Node createDriveIllustration(double width, double height) {
        Canvas canvas = new Canvas(width, height);
        GraphicsContext gc = canvas.getGraphicsContext2D();

        gc.setFill(Color.color(0, 0, 0, 0.08));
        gc.fillRoundRect(14, height - 16, width - 28, 12, 6, 6);

        LinearGradient topGrad = new LinearGradient(0, 8, 0, height - 26, false, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#f1f5f9")),
                new Stop(0.3, Color.web("#e2e8f0")),
                new Stop(1.0, Color.web("#cbd5e1")));
        gc.setFill(topGrad);
        gc.fillRoundRect(12, 8, width - 24, height - 28, 8, 8);

        gc.setStroke(Color.web("#94a3b8"));
        gc.setLineWidth(1.0);
        gc.strokeRoundRect(12, 8, width - 24, height - 28, 8, 8);

        LinearGradient frontGrad = new LinearGradient(0, height - 26, 0, height - 12, false, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#334155")),
                new Stop(1.0, Color.web("#0f172a")));
        gc.setFill(frontGrad);
        gc.fillRoundRect(12, height - 26, width - 24, 18, 6, 6);

        gc.setFill(Color.web("#22c55e"));
        gc.fillOval(26, height - 20, 6, 6);
        gc.setFill(Color.color(0.13, 0.77, 0.36, 0.45));
        gc.fillOval(23, height - 23, 12, 12);

        return canvas;
    }

    public static VBox createCategoryCard(String title, String countText, String iconSymbol, String startHex, String endHex) {
        VBox card = new VBox(4);
        card.setMinWidth(72);
        card.setMaxWidth(Double.MAX_VALUE);
        card.setPrefHeight(80);
        card.setMinHeight(72);
        card.setMaxHeight(86);
        card.setPadding(new Insets(8, 10, 8, 10));
        card.setAlignment(Pos.CENTER_LEFT);
        card.getStyleClass().addAll("aegis-stat", "aegis-stat-" + title.toLowerCase(java.util.Locale.ROOT));
        card.setFocusTraversable(true);
        card.setAccessibleRole(javafx.scene.AccessibleRole.BUTTON);
        card.setAccessibleText(title + ", " + countText);
        card.setOnKeyPressed(event -> {
            if ((event.getCode() == javafx.scene.input.KeyCode.SPACE ||
                 event.getCode() == javafx.scene.input.KeyCode.ENTER) && card.getOnMouseClicked() != null) {
                card.getOnMouseClicked().handle(null);
                event.consume();
            }
        });
        AegisDesign.Mark mark = switch(title) {
            case "Pictures" -> AegisDesign.Mark.IMAGE;
            case "Videos" -> AegisDesign.Mark.FILM;
            case "Audio" -> AegisDesign.Mark.AUDIO;
            case "Documents" -> AegisDesign.Mark.DOC;
            case "Archives" -> AegisDesign.Mark.ARCHIVE;
            default -> AegisDesign.Mark.MENU;
        };
        VBox textBox = new VBox(1);
        textBox.setMinWidth(0);
        Label lblTitle = new Label(title);
        lblTitle.getStyleClass().add("aegis-stat-title");
        Label lblCount = new Label(countText);
        lblCount.getStyleClass().add("aegis-stat-count");
        lblCount.textProperty().addListener((o, before, after) -> card.setAccessibleText(title + ", " + after));
        textBox.getChildren().addAll(lblTitle, lblCount);
        card.getChildren().addAll(AegisDesign.vector(mark), textBox);
        return card;
    }

    public static Node createSuccessFolderBadge(double diameter) {
        StackPane badge = new StackPane();
        badge.setPrefSize(diameter, diameter);

        Circle ring = new Circle(diameter / 2.0);
        ring.setFill(Color.web("#f0fdf4"));
        ring.setStroke(Color.web("#22c55e"));
        ring.setStrokeWidth(5);

        Canvas folderCanvas = new Canvas(diameter * 0.65, diameter * 0.55);
        GraphicsContext gc = folderCanvas.getGraphicsContext2D();
        double w = folderCanvas.getWidth();
        double h = folderCanvas.getHeight();

        gc.setFill(Color.web("#eab308"));
        gc.fillRoundRect(4, 2, w * 0.45, h * 0.35, 6, 6);

        gc.setFill(Color.web("#ca8a04"));
        gc.fillRoundRect(4, h * 0.2, w - 8, h * 0.75, 8, 8);

        LinearGradient flapGrad = new LinearGradient(0, 0, 0, h, false, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#fde047")),
                new Stop(1.0, Color.web("#eab308")));
        gc.setFill(flapGrad);
        gc.fillRoundRect(0, h * 0.3, w, h * 0.7, 8, 8);

        gc.setFill(Color.web("#16a34a"));
        gc.fillOval(w - 20, h - 20, 18, 18);
        gc.setStroke(Color.WHITE);
        gc.setLineWidth(2.5);
        gc.strokeLine(w - 16, h - 11, w - 12, h - 7);
        gc.strokeLine(w - 12, h - 7, w - 6, h - 15);

        badge.getChildren().addAll(ring, folderCanvas);
        return badge;
    }

    /** Measured throughput plotted against scan progress, with a fallback for unknown size. */
    public static class ForensicWaveformPane extends VBox {
        private static final int RECENT = 32;
        private static final int BINS = 240;
        private record SpeedPoint(double progress, double speed) {}
        private final java.util.NavigableMap<Integer, SpeedPoint> progressSamples = new java.util.TreeMap<>();
        private final java.util.ArrayDeque<Double> recentSamples = new java.util.ArrayDeque<>();
        private final Canvas canvas = new Canvas(0, 120);
        private final Label title = new Label("Scan speed");
        private final Label help = new Label("The blue area traces measured speed. The pale background shows scan progress.");
        private boolean writing;
        private double progress = Double.NaN;
        private double latestSpeed;

        public ForensicWaveformPane() {
            super(6);
            setMinWidth(0);
            setMaxWidth(Double.MAX_VALUE);
            setMaxHeight(Double.MAX_VALUE);
            getStyleClass().add("aegis-scan-graph");
            title.getStyleClass().add("aegis-scan-graph-title");
            help.setWrapText(true);
            help.getStyleClass().add("aegis-scan-graph-help");
            canvas.setManaged(false);
            Pane host = new Pane(canvas);
            host.setMinWidth(0);
            host.setMinHeight(108);
            host.setPrefHeight(156);
            host.setMaxHeight(Double.MAX_VALUE);
            VBox.setVgrow(host, Priority.ALWAYS);
            canvas.widthProperty().bind(host.widthProperty());
            canvas.heightProperty().bind(host.heightProperty());
            canvas.widthProperty().addListener((obs, before, after) -> render());
            canvas.heightProperty().addListener((obs, before, after) -> render());
            getChildren().addAll(title, help, host);
            setAccessibleText("Measured speed chart: waiting for data");
        }

        public void setWriteMode(boolean writing) {
            this.writing = writing;
            title.setText(writing ? "Write speed" : "Scan speed");
        }

        public void pushSample(double speed) {
            pushSample(speed, Double.NaN);
        }

        public void pushSample(double speed, double fraction) {
            if (!Double.isFinite(speed) || speed < 0) return;
            boolean known = Double.isFinite(fraction) && fraction >= 0;
            if (known) {
                double clamped = Math.min(1.0, fraction);
                progress = Double.isFinite(progress) ? Math.max(progress, clamped) : clamped;
            } else {
                progress = Double.NaN;
            }
            if (known) {
                help.setText(writing
                        ? "The blue area traces measured write speed. The pale background shows overwrite progress."
                        : "The blue area traces measured speed. The pale background shows scan progress.");
            } else {
                help.setText("Size is unknown. Showing recent measured speeds, with the newest on the right.");
            }
            if (!recentSamples.isEmpty() || speed > 0) {
                latestSpeed = speed;
                if (recentSamples.size() == RECENT) recentSamples.removeFirst();
                recentSamples.addLast(speed);
                if (known) progressSamples.put((int)(progress * BINS), new SpeedPoint(progress, speed));
            }
            setAccessibleText(recentSamples.isEmpty() ? "Measured speed chart: waiting for data" : speedText());
            render();
        }

        private String speedText() {
            return String.format(java.util.Locale.ROOT, "Speed: %.1f MiB/s", latestSpeed);
        }

        public void reset() {
            progressSamples.clear();
            recentSamples.clear();
            progress = Double.NaN;
            latestSpeed = 0;
            help.setText("Waiting for the first measured speed sample.");
            setAccessibleText("Measured speed chart: waiting for data");
            render();
        }

        public void startAnimation() { render(); }
        public void stopAnimation() { render(); }

        private void render() {
            double w = canvas.getWidth(), h = canvas.getHeight();
            if (w < 155 || h < 60) return;
            double left = 47, right = w - 8, top = 8, bottom = h - 24;
            double plotWidth = right - left, plotHeight = bottom - top;
            boolean known = Double.isFinite(progress);
            java.util.List<SpeedPoint> points = new java.util.ArrayList<>();
            if (known) {
                points.addAll(progressSamples.values());
            } else {
                int i = RECENT - recentSamples.size();
                for (double value : recentSamples) points.add(new SpeedPoint((double)i++ / (RECENT - 1), value));
            }
            double peak = points.stream().mapToDouble(SpeedPoint::speed).max().orElse(0.0);
            double step = Math.pow(10, Math.floor(Math.log10(Math.max(peak, 1.0))));
            double ceiling = Math.max(10.0, Math.ceil(peak / step) * step);

            GraphicsContext gc = canvas.getGraphicsContext2D();
            gc.clearRect(0, 0, w, h);
            gc.setFill(Color.WHITE);
            gc.fillRect(left, top, plotWidth, plotHeight);
            if (known && progress > 0) {
                gc.setFill(Color.web("#DCEAFF"));
                gc.fillRect(left, top, plotWidth * progress, plotHeight);
            }
            gc.setFont(javafx.scene.text.Font.font("Segoe UI", 11));
            gc.setLineWidth(1);
            int columns = w < 560 ? 5 : 10;
            for (int i = 0; i <= columns; i++) {
                double x = left + plotWidth * i / columns;
                gc.setStroke(Color.web("#E1E8F2"));
                gc.strokeLine(x, top, x, bottom);
            }
            int rows = h < 190 ? 3 : 5;
            gc.setTextAlign(javafx.scene.text.TextAlignment.RIGHT);
            for (int i = 0; i <= rows; i++) {
                double f = (double)i / rows, y = bottom - plotHeight * f;
                gc.setStroke(Color.web("#DFE7F2"));
                gc.strokeLine(left, y, right, y);
                if (i == 0 || i == rows) {
                    gc.setFill(Color.web("#50627A"));
                    gc.fillText(String.format(java.util.Locale.ROOT, "%.0f", ceiling * f), left - 7, y + 4);
                }
            }
            if (!points.isEmpty()) {
                SpeedPoint first = points.get(0), last = points.get(points.size() - 1);
                if (points.size() > 1) {
                    gc.setFill(Color.web("#78A6ED", 0.72));
                    gc.beginPath();
                    gc.moveTo(left + first.progress() * plotWidth, bottom);
                    for (SpeedPoint p : points) {
                        gc.lineTo(left + p.progress() * plotWidth, bottom - p.speed() / ceiling * plotHeight);
                    }
                    gc.lineTo(left + last.progress() * plotWidth, bottom);
                    gc.closePath();
                    gc.fill();
                }
                gc.setStroke(Color.web("#2259B5"));
                gc.setFill(Color.web("#2259B5"));
                gc.setLineWidth(1.8);
                gc.beginPath();
                gc.moveTo(left + first.progress() * plotWidth, bottom - first.speed() / ceiling * plotHeight);
                for (int i = 1; i < points.size(); i++) {
                    SpeedPoint p = points.get(i);
                    gc.lineTo(left + p.progress() * plotWidth, bottom - p.speed() / ceiling * plotHeight);
                }
                gc.stroke();
                double lastX = left + last.progress() * plotWidth;
                double lastY = bottom - last.speed() / ceiling * plotHeight;
                gc.fillOval(lastX - 2.6, lastY - 2.6, 5.2, 5.2);
                double guide = bottom - latestSpeed / ceiling * plotHeight;
                gc.setLineWidth(1);
                gc.setStroke(Color.web("#71839E"));
                gc.setLineDashes(4, 3);
                gc.strokeLine(left, guide, right, guide);
                gc.setLineDashes();
                String display = speedText();
                var label = new javafx.scene.text.Text(display);
                var font = javafx.scene.text.Font.font("Segoe UI", javafx.scene.text.FontWeight.SEMI_BOLD, 12);
                label.setFont(font);
                double textWidth = label.getLayoutBounds().getWidth();
                double labelY = guide - 7 < top + 14 ? top + 17 : guide - 7;
                gc.setFill(Color.web("#FFFFFF", 0.96));
                gc.fillRoundRect(right - textWidth - 17, labelY - 13, textWidth + 12, 18, 6, 6);
                gc.setFont(font);
                gc.setFill(Color.web("#172B4A"));
                gc.setTextAlign(javafx.scene.text.TextAlignment.RIGHT);
                gc.fillText(display, right - 10, labelY);
            } else {
                gc.setFill(Color.web("#50627A"));
                gc.setTextAlign(javafx.scene.text.TextAlignment.CENTER);
                gc.fillText("Waiting for measured speed", (left + right) / 2, (top + bottom) / 2);
            }
            gc.setLineWidth(1);
            gc.setStroke(Color.web("#C9D6E8"));
            gc.strokeRect(left, top, plotWidth, plotHeight);
            gc.setFont(javafx.scene.text.Font.font("Segoe UI", 11));
            gc.setFill(Color.web("#50627A"));
            gc.setTextAlign(javafx.scene.text.TextAlignment.LEFT);
            gc.fillText(known ? "0%" : "Earlier", left, h - 6);
            gc.setTextAlign(javafx.scene.text.TextAlignment.RIGHT);
            gc.fillText(known ? (writing ? "100% written" : "100% scanned") : "Latest", right, h - 6);
        }
    }

}
