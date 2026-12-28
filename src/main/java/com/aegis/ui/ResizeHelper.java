package com.aegis.ui;

import javafx.scene.Cursor;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.util.function.BooleanSupplier;

/**
 * Utility helper enabling smooth edge and corner resizing for undecorated JavaFX stages.
 */
public final class ResizeHelper {

    private static final int BORDER_THRESHOLD = 6;

    private static final class ResizeState {
        double startX;
        double startY;
        double startWidth;
        double startHeight;
        double stageX;
        double stageY;
        boolean isResizing = false;
        Cursor currentCursor = Cursor.DEFAULT;
    }

    private ResizeHelper() {
        // Utility class
    }

    /**
     * Installs mouse event listeners on the specified scene to allow resizing the undecorated stage.
     *
     * @param stage target JavaFX stage
     * @param scene window scene
     * @param isMaximizedSupplier supplier indicating whether the stage is currently maximized
     */
    public static void addResizeSupport(Stage stage, Scene scene, BooleanSupplier isMaximizedSupplier) {
        final ResizeState state = new ResizeState();

        scene.setOnMouseMoved(e -> {
            if (isMaximizedSupplier.getAsBoolean() || stage.isMaximized()) {
                if (state.currentCursor != Cursor.DEFAULT) {
                    state.currentCursor = Cursor.DEFAULT;
                    scene.setCursor(null);
                }
                return;
            }
            double x = e.getSceneX();
            double y = e.getSceneY();
            double w = scene.getWidth();
            double h = scene.getHeight();

            Cursor newCursor = Cursor.DEFAULT;
            if (x < BORDER_THRESHOLD && y < BORDER_THRESHOLD) {
                newCursor = Cursor.NW_RESIZE;
            } else if (x > w - BORDER_THRESHOLD && y < BORDER_THRESHOLD) {
                newCursor = Cursor.NE_RESIZE;
            } else if (x < BORDER_THRESHOLD && y > h - BORDER_THRESHOLD) {
                newCursor = Cursor.SW_RESIZE;
            } else if (x > w - BORDER_THRESHOLD && y > h - BORDER_THRESHOLD) {
                newCursor = Cursor.SE_RESIZE;
            } else if (x < BORDER_THRESHOLD) {
                newCursor = Cursor.W_RESIZE;
            } else if (x > w - BORDER_THRESHOLD) {
                newCursor = Cursor.E_RESIZE;
            } else if (y < BORDER_THRESHOLD) {
                newCursor = Cursor.N_RESIZE;
            } else if (y > h - BORDER_THRESHOLD) {
                newCursor = Cursor.S_RESIZE;
            }

            if (newCursor != state.currentCursor) {
                state.currentCursor = newCursor;
                scene.setCursor(newCursor == Cursor.DEFAULT ? null : newCursor);
            }
        });

        scene.setOnMousePressed(e -> {
            if (state.currentCursor != Cursor.DEFAULT && !isMaximizedSupplier.getAsBoolean() && !stage.isMaximized()) {
                state.isResizing = true;
                state.startX = e.getScreenX();
                state.startY = e.getScreenY();
                state.startWidth = stage.getWidth();
                state.startHeight = stage.getHeight();
                state.stageX = stage.getX();
                state.stageY = stage.getY();
                e.consume();
            } else {
                state.isResizing = false;
            }
        });

        scene.setOnMouseDragged(e -> {
            if (!state.isResizing || isMaximizedSupplier.getAsBoolean() || stage.isMaximized()) {
                return;
            }
            double dx = e.getScreenX() - state.startX;
            double dy = e.getScreenY() - state.startY;
            Cursor c = state.currentCursor;

            if (c == Cursor.E_RESIZE || c == Cursor.NE_RESIZE || c == Cursor.SE_RESIZE) {
                stage.setWidth(Math.max(stage.getMinWidth(), state.startWidth + dx));
            }
            if (c == Cursor.S_RESIZE || c == Cursor.SW_RESIZE || c == Cursor.SE_RESIZE) {
                stage.setHeight(Math.max(stage.getMinHeight(), state.startHeight + dy));
            }
            if (c == Cursor.W_RESIZE || c == Cursor.NW_RESIZE || c == Cursor.SW_RESIZE) {
                double newWidth = state.startWidth - dx;
                if (newWidth >= stage.getMinWidth()) {
                    stage.setX(state.stageX + dx);
                    stage.setWidth(newWidth);
                }
            }
            if (c == Cursor.N_RESIZE || c == Cursor.NW_RESIZE || c == Cursor.NE_RESIZE) {
                double newHeight = state.startHeight - dy;
                if (newHeight >= stage.getMinHeight()) {
                    stage.setY(state.stageY + dy);
                    stage.setHeight(newHeight);
                }
            }
            e.consume();
        });

        scene.setOnMouseReleased(e -> {
            state.isResizing = false;
            state.currentCursor = Cursor.DEFAULT;
            scene.setCursor(null);
        });
    }
}

