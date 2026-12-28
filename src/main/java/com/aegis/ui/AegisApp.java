package com.aegis.ui;

import com.aegis.util.AegisPaths;

import com.aegis.audit.ReportGenerator;
import com.aegis.blockchain.AuditBlockchain;
import com.aegis.carver.FileCarver;
import com.aegis.carver.RecoveryDestinationGuard;
import java.nio.file.Path;
import com.aegis.eraser.DriveEraser;
import com.aegis.eraser.FileEraser;
import com.aegis.model.CarvedFile;
import com.aegis.model.SanitizationStandard;
import com.aegis.model.StorageDevice;
import com.aegis.nativeio.StorageDetector;
import com.aegis.util.FormatUtil;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.control.*;
import javafx.scene.control.cell.CheckBoxTableCell;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.*;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Callback;
import javafx.util.Duration;

import java.awt.Desktop;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.*;

/**
 * AEGIS Desktop Application - Professional Forensic Interface.
 * Implements the 4-step Disk Drill workflow:
 * Step 1: Select Storage Device -> Step 2: Scan Media & Entropy -> Step 3: Evidence Manifest & Review -> Step 4: Success & Cryptographic Audit.
 */
public class AegisApp extends Application {

    private BorderPane mainLayout;
    private StackPane contentArea;

    private Stage primaryStage;
    private boolean isCustomMaximized = false;
    private double restoreX = 100, restoreY = 100, restoreW = 1100, restoreH = 700;
    private Rectangle windowClip;
    private double dragOffsetX = 0;
    private double dragOffsetY = 0;

    // Collections
    private ObservableList<StorageDevice> deviceList = FXCollections.observableArrayList();
    private final ObservableList<StorageDevice> sanitizableDeviceList = FXCollections.observableArrayList();
    private final List<StorageDevice> masterDeviceList = new ArrayList<>();
    private final Set<String> collapsedDisks = new HashSet<>();
    private ObservableList<CarvedFileItem> carvedFileList = FXCollections.observableArrayList();
    private ObservableList<CarvedFileItem> filteredCarvedFileList =
            FXCollections.observableArrayList(item -> new javafx.beans.Observable[] { item.selectedProperty() });
    private Button resultsRecoverButton;
    private StorageDevice resultsSourceDevice;
    private boolean resultsSelectionRefreshQueued;
    private ObservableList<File> reportList = FXCollections.observableArrayList();

    private StorageDevice selectedDevice;

    // Navigation Buttons
    private Button btnNavStorageDevices;
    private Button btnNavCarver;
    private Button btnNavSanitizer;
    private Button btnNavFileEraser;
    private Button btnNavCertificates;
    private Button btnNavBlockchain;

    private Label breadcrumbLabel;

    // 1. Storage Devices View Components
    private BorderPane drivesViewPane;
    private Label tableItemCountLabel = new Label("0 item(s)");
    private Button btnRefresh;
    private TableView<StorageDevice> drivesTable;
    private VBox rightInspectorPane;
    private Label inspectorDriveName;
    private Label inspectorDriveSubtext;
    private Button btnInspectorSearchData;
    private Button btnInspectorSanitize;
    private Label propType, propModel, propSerial, propVendor, propProtocol, propRevision, propCapacity, propAvailable, propPhysicalNum, propPartitions;
    private VBox childPartitionsBox;
    private VBox inspectorContentBox;
    private VBox inspectorEmptyBox;

    // 2. Scanning / Carving View Components
    private VBox scanningViewPane;
    private ScrollPane scanningScrollPane;
    private Label scanHeaderTitle;
    private Label scanPhaseBadge;
    private Label scanHeaderSubtitle;
    private ProgressBar scanProgressBar;
    private Label scanSpeedEtaLabel;
    private Label scanEntropyLabel;
    private Label lblPicturesCount;
    private Label lblVideosCount;
    private Label lblAudioCount;
    private Label lblDocumentsCount;
    private Label lblArchivesCount;
    private Label lblOtherCount;
    private Label lblRecentDiscovery;
    private AegisUiComponents.ForensicWaveformPane waveformPane;
    private Button btnReviewFoundItems;
    private Button btnPauseResumeScan;

    // Dynamic Dual Sidebar Architecture (Disk Drill Navigation Mode vs Scan Tree Mode)
    private StackPane sidebarContainer;
    private VBox navSidebar;
    private VBox scanSidebar;
    private Label lblSideAllCount;
    private Label lblSidePicCount;
    private Label lblSideVidCount;
    private Label lblSideAudCount;
    private Label lblSideDocCount;
    private Label lblSideArcCount;
    private Label lblSideOthCount;
    private final Object scanPauseLock = new Object();
    private volatile boolean isScanPaused = false;
    private volatile boolean isScanCancelled = false;
    private volatile long pauseStartedAtMs = 0L;
    private volatile long totalPausedMs = 0L;

    // 3. Results Gallery / Table View Components
    private BorderPane resultsViewPane;
    private FlowPane galleryFlowPane;
    private TableView<CarvedFileItem> resultsTableView;
    private StackPane viewModeSwitcherArea;
    private boolean isGalleryView = true;
    private Label resultsHeaderTitle;
    private Label resultsHeaderSubtitle;
    private Label resultPreviewTitle;
    private Label resultPreviewSubtitle;
    private ImageView resultPreviewImageView;
    private StackPane previewContainerBox;
    private Label resultPreviewFormat;
    private Label resultPreviewLba;
    private Label resultPreviewHash;
    private Label resultPreviewScore;
    private Label resultPreviewEntropy;
    private Button btnOpenRecoveredFile;
    private Button btnCopyHash;
    private Label bottomSelectionStatsLabel;
    private TextField destinationPathField;
    private String activeCategoryMode = "ALL"; // ALL, EXT, OTHER
    private List<String> activeCategoryExtensions = Collections.emptyList();
    private String activeSearchQuery = "";
    private Thread activeScanThread;
    private ScrollPane sanitizerScrollPane;
    private ScrollPane fileEraserScrollPane;

    // 4. Dedicated Sanitizer View Components
    private VBox sanitizerDedicatedPane;
    private ComboBox<StorageDevice> comboSanitizerTarget;
    private ComboBox<SanitizationStandard> comboSanitizerStandard;
    private Label lblSanitizerDescription;
    private Label lblSanitizerPasses;

    // 5. Dedicated File & Slack Shredder Components
    private VBox fileEraserDedicatedPane;

    // 6. Success Screen Components
    private VBox successViewPane;
    private Label successTitle;
    private Label successSummary;
    private Label successSourceDrive;
    private Label successDestinationPath;
    private Label successBlockchainBadge;
    private File lastGeneratedCert;
    private Button btnSuccessAuditPdf;

    // Bottom Status & Activity Log
    private Label bottomStatusLabel;
    private SessionActivityPane diagnostics;
    private String recoveryOperationId;
    private String activeDiagnosticOperation = "SESSION";
    private boolean logOpen = false;
    private VBox logDrawer;
    private Button btnToggleLog;
    private Timeline drawerAnimation = null;
    private static final double DRAWER_TARGET_HEIGHT = 292.0;

    public static class CarvedFileItem {
        private final CarvedFile file;
        private final SimpleBooleanProperty selected = new SimpleBooleanProperty(true);

        public CarvedFileItem(CarvedFile file) {
            this.file = file;
        }

        public CarvedFile getFile() { return file; }
        public boolean isSelected() { return selected.get(); }
        public void setSelected(boolean val) { this.selected.set(val); }
        public SimpleBooleanProperty selectedProperty() { return selected; }
    }

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage primaryStage) {
        this.primaryStage = primaryStage;
        primaryStage.setTitle("AEGIS - Active Erasure and Guarded Information Suite");

        // Application Icon across multiple resolutions (16x16 up to 256x256) derived from app-icon.svg
        try {
            primaryStage.getIcons().addAll(
                    AegisUiComponents.createAppIconImage(16),
                    AegisUiComponents.createAppIconImage(32),
                    AegisUiComponents.createAppIconImage(48),
                    AegisUiComponents.createAppIconImage(64),
                    AegisUiComponents.createAppIconImage(128),
                    AegisUiComponents.createAppIconImage(256)
            );
        } catch (Exception e) {
            System.err.println("Could not initialize stage icon: " + e.getMessage());
        }

        mainLayout = new BorderPane();
        mainLayout.getStyleClass().add("aegis-window");
        mainLayout.setStyle("-fx-background-color: #f7f8fa; -fx-font-family: 'System'; -fx-border-color: #d1d5db; -fx-border-width: 1px;");

        // Top App Bar (clean, minimalist Disk Drill styling with integrated window controls)
        mainLayout.setTop(createTopAppBar());

        // Left Navigation Sidebar
        mainLayout.setLeft(createSidebar());

        // Center Dynamic Content Area
        contentArea = new StackPane();
        contentArea.setStyle("-fx-background-color: #ffffff;");
        mainLayout.setCenter(contentArea);
        contentArea.getChildren().addListener((javafx.collections.ListChangeListener<Node>) change -> {
            while (change.next()) if (change.wasAdded()) change.getAddedSubList().forEach(AegisDesign::decorate);
        });

        // Bottom Activity Bar & Collapsible Forensic Log
        mainLayout.setBottom(createBottomBar());
        AegisDesign.decorate(mainLayout.getTop());
        AegisDesign.decorate(mainLayout.getBottom());

        // Build All Views
        setupDrivesView();
        setupScanningView();
        setupResultsView();
        setupSanitizerDedicatedView();
        setupFileEraserDedicatedView();
        setupSuccessView();

        // Default Screen: Step 1 Storage Devices
        showDrivesView();

        // Calculate responsive window dimensions based on usable display bounds
        Rectangle2D visualBounds = Screen.getPrimary().getVisualBounds();
        double screenW = visualBounds.getWidth();
        double screenH = visualBounds.getHeight();
        double minWidth = Math.min(860, screenW);
        double defaultWidth = Math.min(screenW, Math.min(1240, Math.max(minWidth, screenW * 0.88)));
        double minHeight = Math.min(500, screenH);
        double defaultHeight = Math.min(screenH, Math.min(740, Math.max(minHeight, screenH * 0.85)));

        // Apple macOS curved window edges with dynamic clipping
        windowClip = new Rectangle();
        windowClip.setArcWidth(24);
        windowClip.setArcHeight(24);
        windowClip.widthProperty().bind(mainLayout.widthProperty());
        windowClip.heightProperty().bind(mainLayout.heightProperty());
        mainLayout.setClip(windowClip);
        mainLayout.setStyle("-fx-background-color: #f7f8fa; -fx-font-family: 'System'; " +
                "-fx-border-color: rgba(0, 0, 0, 0.20); -fx-border-width: 1px; -fx-background-radius: 12; -fx-border-radius: 12;");

        Scene scene = new Scene(mainLayout, defaultWidth, defaultHeight);
        scene.setFill(Color.TRANSPARENT);
        applyModernTheme(scene);

        primaryStage.initStyle(StageStyle.TRANSPARENT);
        primaryStage.setMinWidth(minWidth);
        primaryStage.setMinHeight(minHeight);
        primaryStage.setWidth(defaultWidth);
        primaryStage.setHeight(defaultHeight);
        primaryStage.setScene(scene);
        primaryStage.centerOnScreen();

        // Add edge-drag resizing support for transparent stage (respects custom maximized state)
        ResizeHelper.addResizeSupport(primaryStage, scene, () -> isCustomMaximized);

        primaryStage.show();

        diagnostic("SESSION", "INFO", "SESSION.START", "Aegis desktop session initialized.");
        refreshStorageDevices();
        refreshReports();
        startDeviceHotplugWatcher();
    }

    private void toggleMaximize() {
        if (primaryStage == null) return;

        if (isCustomMaximized) {
            // Restore window to normal floating macOS curved geometry
            isCustomMaximized = false;
            primaryStage.setX(restoreX);
            primaryStage.setY(restoreY);
            primaryStage.setWidth(restoreW);
            primaryStage.setHeight(restoreH);
            applyWindowState(false);
        } else {
            // Save restore bounds before maximizing
            restoreX = primaryStage.getX();
            restoreY = primaryStage.getY();
            restoreW = primaryStage.getWidth();
            restoreH = primaryStage.getHeight();

            // Find current screen's visual bounds (EXCLUDES Windows taskbar!)
            Screen targetScreen = Screen.getScreensForRectangle(restoreX, restoreY, restoreW, restoreH)
                    .stream().findFirst().orElse(Screen.getPrimary());
            Rectangle2D visualBounds = targetScreen.getVisualBounds();

            isCustomMaximized = true;
            primaryStage.setX(visualBounds.getMinX());
            primaryStage.setY(visualBounds.getMinY());
            primaryStage.setWidth(visualBounds.getWidth());
            primaryStage.setHeight(visualBounds.getHeight());
            applyWindowState(true);
        }
    }

    private void applyWindowState(boolean isMax) {
        if (windowClip != null) {
            windowClip.setArcWidth(isMax ? 0 : 24);
            windowClip.setArcHeight(isMax ? 0 : 24);
        }
        if (mainLayout != null) {
            if (isMax) {
                mainLayout.setStyle("-fx-background-color: #f7f8fa; -fx-font-family: 'System'; " +
                        "-fx-border-color: transparent; -fx-border-width: 0px; -fx-background-radius: 0; -fx-border-radius: 0;");
            } else {
                mainLayout.setStyle("-fx-background-color: #f7f8fa; -fx-font-family: 'System'; " +
                        "-fx-border-color: rgba(0, 0, 0, 0.20); -fx-border-width: 1px; -fx-background-radius: 12; -fx-border-radius: 12;");
            }
        }
    }

    // =========================================================================
    // TOP NAVIGATION APP BAR & UNIFIED TOOLBAR (APPLE macOS LIGHT THEME)
    // =========================================================================
    private Node createTopAppBar() {
        HBox bar = new HBox(10);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPrefHeight(48);
        bar.setMinHeight(48);
        bar.setMaxHeight(48);
        bar.setPadding(new Insets(0, 16, 0, 16));
        bar.setStyle("-fx-background-color: #fafafc; -fx-border-color: #e5e5ea; -fx-border-width: 0 0 1px 0;");

        // Window drag handling on the top header
        bar.setOnMousePressed(e -> {
            dragOffsetX = e.getSceneX();
            dragOffsetY = e.getSceneY();
        });
        bar.setOnMouseDragged(e -> {
            if (primaryStage != null) {
                if (isCustomMaximized) {
                    double relX = e.getX() / bar.getWidth();
                    toggleMaximize();
                    primaryStage.setX(e.getScreenX() - (primaryStage.getWidth() * relX));
                    primaryStage.setY(e.getScreenY() - 20);
                    dragOffsetX = primaryStage.getWidth() * relX;
                    dragOffsetY = 20;
                } else {
                    primaryStage.setX(e.getScreenX() - dragOffsetX);
                    primaryStage.setY(e.getScreenY() - dragOffsetY);
                }
            }
        });
        bar.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2 && primaryStage != null) {
                toggleMaximize();
            }
        });

        // 1. Left: Authentic Apple macOS Traffic Lights (Close, Minimize, Zoom)
        Node trafficLights = AegisUiComponents.createWindowControls(primaryStage, this::toggleMaximize);

        // Apple Hairline Divider
        Region divider = new Region();
        divider.setPrefWidth(1);
        divider.setPrefHeight(14);
        divider.setMaxHeight(14);
        divider.setStyle("-fx-background-color: #e5e5ea;");

        // Apple SF Symbol Sidebar.left Toggle
        Button btnSidebarToggle = AegisUiComponents.createSidebarToggle(() -> {
            if (sidebarContainer != null) {
                sidebarContainer.setVisible(!sidebarContainer.isVisible());
                sidebarContainer.setManaged(sidebarContainer.isVisible());
            }
        });

        // Apple-Grade Squircle Brand Logo + Pro Badge
        Node brandLogo = AegisUiComponents.createBrandLogo();
        brandLogo.setStyle("-fx-cursor: hand;");
        brandLogo.setOnMouseClicked(e -> showDrivesView());

        // 2. Dynamic Apple Context Capsule
        breadcrumbLabel = new Label("Storage Devices");
        breadcrumbLabel.setMinWidth(0);
        breadcrumbLabel.setMaxWidth(320);
        HBox.setHgrow(breadcrumbLabel, Priority.SOMETIMES);
        breadcrumbLabel.setStyle("-fx-font-family: 'System'; " +
                "-fx-font-size: 11px; -fx-font-weight: 600; -fx-text-fill: #6e6e73; " +
                "-fx-background-color: #f2f2f7; -fx-background-radius: 999px; -fx-padding: 3 10;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        // 3. Right: Apple macOS Unified Toolbar Action Pills
        Button btnAttachImage = new Button("Attach Image");
        btnAttachImage.getStyleClass().add("aegis-header-action");
        btnAttachImage.setOnAction(e -> attachDiskImageDialog());

        Button btnQuickDemo = new Button("Sample Disk");
        btnQuickDemo.getStyleClass().add("aegis-header-action");
        btnQuickDemo.setOnAction(e -> runFullBenchmarkDemo());
        Button btnHelp = new Button();
        btnHelp.getStyleClass().add("aegis-header-icon");
        btnHelp.setGraphic(AegisDesign.vector(AegisDesign.Mark.BOOK));
        btnHelp.setAccessibleText("Help and documentation");
        btnHelp.setTooltip(new Tooltip("Help and documentation"));
        btnHelp.setOnAction(e -> AegisDialogs.showHelpDocumentationDialog());

        HBox rightToolbar = new HBox(6);
        rightToolbar.setAlignment(Pos.CENTER_RIGHT);
        rightToolbar.getChildren().addAll(btnAttachImage, btnQuickDemo, btnHelp);

        bar.getChildren().addAll(trafficLights, divider, btnSidebarToggle, brandLogo, breadcrumbLabel, spacer, rightToolbar);
        return bar;
    }

    private void setStep(int step, String breadcrumbText) {
        if (breadcrumbLabel != null) {
            breadcrumbLabel.setText(breadcrumbText != null ? breadcrumbText : "");
        }
    }

    // =========================================================================
    // LEFT SIDEBAR (DYNAMIC DISK DRILL ARCHITECTURE)
    // =========================================================================
    private Node createSidebar() {
        sidebarContainer = new StackPane();
        navSidebar = createNavSidebar();
        scanSidebar = createScanSidebar();
        sidebarContainer.getChildren().setAll(navSidebar);
        AegisDesign.decorate(navSidebar);
        AegisDesign.decorate(scanSidebar);
        ScrollPane rail = new ScrollPane(sidebarContainer);
        rail.setFitToWidth(true);
        rail.setFitToHeight(true);
        rail.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        rail.getStyleClass().add("aegis-rail");
        rail.visibleProperty().bind(sidebarContainer.visibleProperty());
        rail.managedProperty().bind(sidebarContainer.managedProperty());
        return rail;
    }

    private VBox createNavSidebar() {
        VBox sidebar = new VBox(6);
        sidebar.setPrefWidth(190);
        sidebar.setMinWidth(180);
        sidebar.setMaxWidth(205);
        sidebar.setPadding(new Insets(16, 12, 16, 12));
        sidebar.setStyle("-fx-background-color: #f5f5f6; -fx-border-color: #e1e3e6; -fx-border-width: 0 1 0 0;");

        Label lblSection1 = new Label("DATA RECOVERY");
        lblSection1.setStyle("-fx-font-size: 10px; -fx-font-weight: 800; -fx-text-fill: #6b7280; -fx-padding: 4 10 4 10;");

        btnNavStorageDevices = createSidebarNavButton("Storage Devices", AegisDesign.vector(AegisDesign.Mark.DRIVE), true);
        btnNavStorageDevices.setOnAction(e -> showDrivesView());

        btnNavCarver = createSidebarNavButton("Evidence Carver", AegisDesign.vector(AegisDesign.Mark.SEARCH), false);
        btnNavCarver.setOnAction(e -> {
            if (!carvedFileList.isEmpty()) {
                showResultsView();
            } else if (selectedDevice != null) {
                showCarvingConfirmationDialog(selectedDevice);
            } else {
                showAlert("Select Storage Drive", "Please select a storage device from the list first, or attach a forensic disk image.");
            }
        });

        Label lblSection2 = new Label("SANITIZATION & WIPING");
        lblSection2.setStyle("-fx-font-size: 10px; -fx-font-weight: 800; -fx-text-fill: #6b7280; -fx-padding: 14 10 4 10;");

        btnNavSanitizer = createSidebarNavButton("Drive Sanitizer", AegisDesign.vector(AegisDesign.Mark.SHIELD), false);
        btnNavSanitizer.setOnAction(e -> showDriveReviewView());

        btnNavFileEraser = createSidebarNavButton("File Eraser", AegisDesign.vector(AegisDesign.Mark.ERASE), false);
        btnNavFileEraser.setOnAction(e -> showFileEraserDedicatedView());

        Label lblSection3 = new Label("AUDIT & BLOCKCHAIN");
        lblSection3.setStyle("-fx-font-size: 10px; -fx-font-weight: 800; -fx-text-fill: #6b7280; -fx-padding: 14 10 4 10;");

        btnNavCertificates = createSidebarNavButton("Audit Certificates", AegisDesign.vector(AegisDesign.Mark.DOC), false);
        btnNavCertificates.setOnAction(e -> showCertificatesView());

        btnNavBlockchain = createSidebarNavButton("Blockchain Ledger", AegisDesign.vector(AegisDesign.Mark.LINK), false);
        btnNavBlockchain.setOnAction(e -> showBlockchainLedgerView());

        AegisDesign.section(lblSection1);
        AegisDesign.section(lblSection2);
        AegisDesign.section(lblSection3);
        sidebar.getChildren().addAll(lblSection1, btnNavStorageDevices, btnNavCarver,
                lblSection2, btnNavSanitizer, btnNavFileEraser,
                lblSection3, btnNavCertificates, btnNavBlockchain);
        return sidebar;
    }

    private VBox createScanSidebar() {
        VBox sidebar = new VBox(4);
        sidebar.getStyleClass().add("aegis-scan-sidebar");
        sidebar.setPrefWidth(190);
        sidebar.setMinWidth(180);
        sidebar.setMaxWidth(205);
        sidebar.setPadding(new Insets(16, 12, 16, 12));
        sidebar.setStyle("-fx-background-color: #f5f5f6; -fx-border-color: #e1e3e6; -fx-border-width: 0 1 0 0;");

        // Top Dashboard Pill (home.png)
        HBox btnDashboard = new HBox(8);
        btnDashboard.setAlignment(Pos.CENTER_LEFT);
        btnDashboard.setPadding(new Insets(8, 12, 8, 12));
        btnDashboard.setStyle("-fx-background-color: #e5e7eb; -fx-background-radius: 6; -fx-cursor: hand;");
        Node iconDash = AegisDesign.vector(AegisDesign.Mark.GRID);
        Label lblDash = new Label("Scan progress");
        lblDash.getStyleClass().add("aegis-scan-nav-title");
        Region spDash = new Region();
        HBox.setHgrow(spDash, Priority.ALWAYS);
        Label spinner = new Label("●");
        spinner.setStyle("-fx-font-size: 10px; -fx-text-fill: #0078d4;");
        btnDashboard.getChildren().addAll(iconDash, lblDash, spDash);
        btnDashboard.setOnMouseClicked(e -> {
            setStep(2, "Step 2: Scan for files");
            contentArea.getChildren().clear();
            contentArea.getChildren().add(scanningScrollPane != null ? scanningScrollPane : scanningViewPane);
        });

        Label lblSectionResults = new Label("SCAN RESULTS");
        lblSectionResults.getStyleClass().add("aegis-section");

        lblSideAllCount = new Label("0");
        Node rowAll = createScanSidebarRow(AegisDesign.vector(AegisDesign.Mark.DRIVE), "All Files", lblSideAllCount, () -> filterAndShowResults("ALL"));

        lblSidePicCount = new Label("0");
        Node rowPic = createScanSidebarRow(AegisDesign.vector(AegisDesign.Mark.IMAGE), "Pictures", lblSidePicCount, () -> filterAndShowResults(".jpg", ".png"));

        lblSideVidCount = new Label("0");
        Node rowVid = createScanSidebarRow(AegisDesign.vector(AegisDesign.Mark.FILM), "Videos", lblSideVidCount, () -> filterAndShowResults(".mp4", ".avi"));

        lblSideAudCount = new Label("0");
        Node rowAud = createScanSidebarRow(AegisDesign.vector(AegisDesign.Mark.AUDIO), "Audio", lblSideAudCount, () -> filterAndShowResults(".mp3", ".wav"));

        lblSideDocCount = new Label("0");
        Node rowDoc = createScanSidebarRow(AegisDesign.vector(AegisDesign.Mark.DOC), "Documents", lblSideDocCount, () -> filterAndShowResults(".pdf"));

        lblSideArcCount = new Label("0");
        Node rowArc = createScanSidebarRow(AegisDesign.vector(AegisDesign.Mark.ARCHIVE), "Archives", lblSideArcCount, () -> filterAndShowResults(".zip", ".7z"));

        lblSideOthCount = new Label("0");
        Node rowOth = createScanSidebarRow(AegisDesign.vector(AegisDesign.Mark.MENU), "Other", lblSideOthCount, () -> filterAndShowResults("OTHER"));

        Region spSide = new Region();
        VBox.setVgrow(spSide, Priority.ALWAYS);

        Button btnShowInExplorer = new Button("Open in Explorer");
        btnShowInExplorer.setMaxWidth(Double.MAX_VALUE);
        btnShowInExplorer.setAlignment(Pos.CENTER);
        btnShowInExplorer.setStyle("-fx-background-color: #ffffff; -fx-border-color: #e5e7eb; -fx-text-fill: #111827; -fx-font-size: 11.5px; -fx-font-weight: bold; -fx-padding: 8 10; -fx-background-radius: 6; -fx-cursor: hand;");
        btnShowInExplorer.setOnAction(e -> {
            try {
                File dir = AegisPaths.evidence().toFile();
                if (!dir.exists()) dir.mkdirs();
                Desktop.getDesktop().open(dir);
            } catch (Exception ex) {
                activity("FAILED", "Open folder", "Windows could not open the folder.");
            }
        });

        sidebar.getChildren().addAll(
                btnDashboard, lblSectionResults,
                rowAll, rowPic, rowVid, rowAud, rowDoc, rowArc, rowOth,
                spSide, btnShowInExplorer
        );
        return sidebar;
    }

    private Node createScanSidebarRow(Node iconNode, String title, Label countBadge, Runnable onClick) {
        HBox row = new HBox(8);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(6, 10, 6, 10));
        row.setStyle("-fx-background-color: transparent; -fx-background-radius: 6; -fx-cursor: hand;");

        Label lblTitle = new Label(title);
        lblTitle.getStyleClass().add("aegis-scan-result");

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        row.getChildren().addAll(iconNode, lblTitle, sp);

        if (countBadge != null) {
            countBadge.setStyle("-fx-background-color: #e5e7eb; -fx-text-fill: #4b5563; -fx-font-size: 11px; -fx-font-weight: 600; -fx-padding: 1 6; -fx-background-radius: 10;");
            row.getChildren().add(countBadge);
        }

        row.setOnMouseEntered(e -> row.setStyle("-fx-background-color: #edf2f7; -fx-background-radius: 6; -fx-cursor: hand;"));
        row.setOnMouseExited(e -> row.setStyle("-fx-background-color: transparent; -fx-background-radius: 6; -fx-cursor: hand;"));
        row.setOnMouseClicked(e -> {
            if (onClick != null) onClick.run();
        });

        return row;
    }

    private Button createSidebarNavButton(String text, Node vectorIcon, boolean active) {
        Button btn = new Button(text);
        btn.getStyleClass().add("aegis-nav");
        btn.setGraphic(vectorIcon);
        btn.setGraphicTextGap(10);
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.setAlignment(Pos.CENTER_LEFT);
        btn.setStyle(active ? getActiveNavStyle() : getInactiveNavStyle());
        return btn;
    }

    private String getActiveNavStyle() {
        return "-fx-background-color: #e3e5e8; -fx-text-fill: #262b33; -fx-font-weight: bold; -fx-font-size: 13px; -fx-padding: 8 12; -fx-background-radius: 8; -fx-cursor: hand;";
    }

    private String getInactiveNavStyle() {
        return "-fx-background-color: transparent; -fx-text-fill: #4e555f; -fx-font-size: 13px; -fx-padding: 8 12; -fx-background-radius: 6; -fx-cursor: hand;";
    }

    private void setActiveNav(Button btn) {
        btnNavStorageDevices.setStyle(getInactiveNavStyle());
        btnNavCarver.setStyle(getInactiveNavStyle());
        btnNavSanitizer.setStyle(getInactiveNavStyle());
        btnNavFileEraser.setStyle(getInactiveNavStyle());
        btnNavCertificates.setStyle(getInactiveNavStyle());
        btnNavBlockchain.setStyle(getInactiveNavStyle());
        btn.setStyle(getActiveNavStyle());
    }

    // =========================================================================
    // 1. STORAGE DEVICES VIEW (STEP 1: SELECT YOUR DEVICE)
    // =========================================================================
    private void toggleDiskCollapse(StorageDevice disk) {
        if (disk == null || !disk.isPhysical()) return;
        String path = disk.getDevicePath();
        if (collapsedDisks.contains(path)) {
            collapsedDisks.remove(path);
        } else {
            collapsedDisks.add(path);
        }
        updateVisibleDeviceList();
    }

    private final CheckBox showSystemPartitions = new CheckBox("Show system partitions");

    private void updateVisibleDeviceList() {
        if (contentArea != null && !contentArea.getChildren().isEmpty()
                && contentArea.getChildren().get(0) instanceof DriveReviewPane review) {
            review.acceptQuickSnapshot(com.aegis.nativeio.DriveReviewInventory.summarize(masterDeviceList));
        }
        StorageDevice selected = (drivesTable != null && drivesTable.getSelectionModel() != null)
                ? drivesTable.getSelectionModel().getSelectedItem() : null;

        deviceList.clear();
        boolean parentCollapsed = false;
        Set<String> systemDiskPaths = new HashSet<>();
        for (StorageDevice dev : masterDeviceList) {
            if (!dev.isProtectedSystemDrive()) continue;
            String parent = dev.isPhysical() ? dev.getDevicePath() : dev.getParentDevicePath();
            if (parent != null) systemDiskPaths.add(parent.toLowerCase(Locale.ROOT));
        }

        for (StorageDevice dev : masterDeviceList) {
            if (dev.isPhysical()) {
                deviceList.add(dev);
                parentCollapsed = collapsedDisks.contains(dev.getDevicePath());
            } else {
                // Logical volume: only display if its parent hardware disk is expanded
                if (!parentCollapsed && (showSystemPartitions.isSelected() || !isTechnicalPartition(dev, systemDiskPaths))) {
                    deviceList.add(dev);
                }
            }
        }

        if (drivesTable != null) {
            if (selected != null && deviceList.contains(selected)) {
                drivesTable.getSelectionModel().select(selected);
                updateRightInspector(selected);
            } else {
                drivesTable.getSelectionModel().clearSelection();
                showInspectorEmptyState();
            }
        }

        if (tableItemCountLabel != null) {
            long drives = masterDeviceList.stream().filter(StorageDevice::isPhysical).count();
            long volumes = deviceList.stream().filter(d -> !d.isPhysical() && !isDiskImage(d)).count();
            long images = deviceList.stream().filter(AegisApp::isDiskImage).count();
            String count = drives + (drives == 1 ? " drive" : " drives")
                    + " \u2022 " + volumes + (volumes == 1 ? " visible volume" : " visible volumes");
            if (images > 0) count += " \u2022 " + images + (images == 1 ? " image" : " images");
            tableItemCountLabel.setText(count);
        }
        StorageDevice previous = comboSanitizerTarget == null ? null : comboSanitizerTarget.getValue();
        sanitizableDeviceList.setAll(masterDeviceList.stream().filter(AegisApp::isDiskImage).toList());
        if (comboSanitizerTarget != null) {
            comboSanitizerTarget.setValue(sanitizableDeviceList.contains(previous) ? previous : null);
        }
    }

    private static boolean isTechnicalPartition(StorageDevice device, Set<String> systemDiskPaths) {
        String parent = device.getParentDevicePath();
        if (parent == null || device.isLetteredVolume() || isDiskImage(device)) return false;
        String model = device.getModel() == null ? "" : device.getModel().toLowerCase(Locale.ROOT);
        return systemDiskPaths.contains(parent.toLowerCase(Locale.ROOT))
                || model.contains("efi system") || model.contains("recovery partition")
                || model.contains("microsoft reserved");
    }

    private static boolean isDiskImage(StorageDevice device) {
        if (device == null || device.isProtectedSystemDrive() || device.isPhysical() || device.getDevicePath() == null) return false;
        String path = device.getDevicePath().toLowerCase(Locale.ROOT);
        return path.endsWith(".img") || path.endsWith(".raw");
    }

    @SuppressWarnings("unchecked")
    private void setupDrivesView() {
        drivesViewPane = new BorderPane();

        VBox centerBox = new VBox(8);
        centerBox.setPadding(new Insets(14, 16, 14, 16));

        HBox subheader = new HBox(12);
        subheader.setAlignment(Pos.CENTER_LEFT);
        subheader.setPadding(new Insets(0, 0, 4, 2));

        tableItemCountLabel.setText("Scanning storage controllers...");
        tableItemCountLabel.setStyle("-fx-font-family: 'System'; " +
                "-fx-font-size: 13px; -fx-font-weight: 500; -fx-text-fill: #6e6e73;");

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        btnRefresh = new Button("\u21BB Refresh");
        btnRefresh.setStyle("-fx-background-color: transparent; -fx-text-fill: #0071e3; -fx-font-size: 11.5px; -fx-font-weight: 600; -fx-cursor: hand; -fx-padding: 3 8; -fx-background-radius: 6;");
        btnRefresh.setOnMouseEntered(e -> {
            if (!btnRefresh.isDisable()) {
                btnRefresh.setStyle("-fx-background-color: rgba(0, 113, 227, 0.08); -fx-text-fill: #0071e3; -fx-font-size: 11.5px; -fx-font-weight: 600; -fx-cursor: hand; -fx-padding: 3 8; -fx-background-radius: 6;");
            }
        });
        btnRefresh.setOnMouseExited(e -> {
            if (!btnRefresh.isDisable()) {
                btnRefresh.setStyle("-fx-background-color: transparent; -fx-text-fill: #0071e3; -fx-font-size: 11.5px; -fx-font-weight: 600; -fx-cursor: hand; -fx-padding: 3 8; -fx-background-radius: 6;");
            }
        });
        btnRefresh.setOnAction(e -> refreshStorageDevices());

        showSystemPartitions.setStyle("-fx-font-size: 11.5px; -fx-text-fill: #485565;");
        showSystemPartitions.setTooltip(new Tooltip("Show EFI, recovery, and unlettered system partitions. Changes the list only."));
        showSystemPartitions.selectedProperty().addListener((observable, before, after) -> updateVisibleDeviceList());
        subheader.getChildren().addAll(tableItemCountLabel, sp, showSystemPartitions, btnRefresh);

        drivesTable = new TableView<>();
        drivesTable.setMinWidth(0);
        drivesTable.setItems(deviceList);
        drivesTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        drivesTable.setPlaceholder(createTableLoadingPlaceholder());

        // Double-click row on physical disk to expand/collapse child volumes
        drivesTable.setRowFactory(tv -> {
            TableRow<StorageDevice> row = new TableRow<>() {
                @Override
                protected void updateItem(StorageDevice item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setStyle("-fx-background-color: transparent; -fx-border-color: transparent;");
                    } else {
                        setStyle("");
                    }
                }
            };
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) {
                    StorageDevice rowDev = row.getItem();
                    if (rowDev != null && rowDev.isPhysical()) {
                        toggleDiskCollapse(rowDev);
                    }
                }
            });
            return row;
        });

        drivesTable.setOnMouseClicked(e -> {
            if (e.getTarget() instanceof TableView || (e.getTarget() instanceof Node && ((Node) e.getTarget()).getStyleClass().contains("filler"))) {
                drivesTable.getSelectionModel().clearSelection();
                showInspectorEmptyState();
            }
        });

        TableColumn<StorageDevice, StorageDevice> colName = new TableColumn<>("Device / Disk");
        colName.setMinWidth(150);
        colName.setPrefWidth(300);
        colName.setSortable(false);
        colName.setCellValueFactory(d -> new javafx.beans.property.SimpleObjectProperty<>(d.getValue()));
        colName.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(StorageDevice dev, boolean empty) {
                super.updateItem(dev, empty);
                if (empty || dev == null) {
                    setGraphic(null);
                    setText(null);
                } else {
                    HBox box = new HBox(8);
                    box.setAlignment(Pos.CENTER_LEFT);

                    boolean isPhysical = dev.isPhysical();
                    if (isPhysical) {
                        boolean isCollapsed = collapsedDisks.contains(dev.getDevicePath());
                        final StorageDevice currentDev = dev;
                        Button chevronBtn = AegisUiComponents.createVectorChevronButton(!isCollapsed, () -> {
                            toggleDiskCollapse(currentDev);
                        });

                        Node diskIcon = AegisUiComponents.createVectorHardwareDiskRowIcon();
                        String nameStr = (dev.getModel() != null && !dev.getModel().isEmpty()) ? dev.getModel() : dev.getDevicePath();
                        Label nameLabel = new Label(nameStr);
                        nameLabel.setStyle("-fx-font-family: -apple-system, 'SF Pro Display', 'Segoe UI', system-ui, sans-serif; -fx-font-weight: 700; -fx-text-fill: #0f172a; -fx-font-size: 13px;");
                        box.getChildren().addAll(chevronBtn, diskIcon, nameLabel);
                    } else {
                        // Clean, modern visual indentation matching Disk Drill & Apple macOS (no ASCII tree symbols)
                        Region indent = new Region();
                        indent.setMinWidth(28);
                        indent.setPrefWidth(28);

                        String nameStr = (dev.getModel() != null && !dev.getModel().isEmpty()) ? dev.getModel() : dev.getDevicePath();
                        boolean isWindowsDrive = dev.isProtectedSystemDrive();
                        boolean isLetteredVol = dev.isLetteredVolume();

                        Node volIcon = isWindowsDrive
                                ? AegisUiComponents.createVectorWindowsLogoIcon()
                                : (isLetteredVol ? AegisUiComponents.createVectorFolderIcon(16) : AegisUiComponents.createVectorHardDriveIcon(16));
                        Label nameLabel = new Label(nameStr);
                        nameLabel.setStyle(isLetteredVol
                                ? "-fx-font-family: 'System'; -fx-font-weight: 600; -fx-text-fill: #1e293b; -fx-font-size: 12.5px;"
                                : "-fx-font-family: 'System'; -fx-font-weight: 500; -fx-text-fill: #475569; -fx-font-size: 12px;");
                        box.getChildren().addAll(indent, volIcon, nameLabel);
                    }
                    setGraphic(box);
                    setText(null);
                }
            }
        });

        TableColumn<StorageDevice, String> colType = new TableColumn<>("Type");
        colType.setMinWidth(75);
        colType.setPrefWidth(100);
        colType.setSortable(false);
        colType.setCellValueFactory(d -> {
            StorageDevice dev = d.getValue();
            if (dev.isPhysical()) return new SimpleStringProperty("Hardware disk");
            if (dev.isLetteredVolume()) return new SimpleStringProperty("Logical volume");
            return new SimpleStringProperty("Partition");
        });

        TableColumn<StorageDevice, String> colBus = new TableColumn<>("Connection / FS");
        colBus.setMinWidth(65);
        colBus.setPrefWidth(95);
        colBus.setSortable(false);
        colBus.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getInterfaceType()));

        TableColumn<StorageDevice, String> colCapacity = new TableColumn<>("Capacity");
        colCapacity.setMinWidth(65);
        colCapacity.setPrefWidth(90);
        colCapacity.setSortable(false);
        colCapacity.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getFormattedSize()));

        // Disk Drill Protection Column (Subtle outline shield header, verified volume badges, perfectly centered)
        TableColumn<StorageDevice, StorageDevice> colProtection = new TableColumn<>();
        Node headerShield = AegisUiComponents.createHeaderShield(14);
        StackPane headerBox = new StackPane(headerShield);
        headerBox.setAlignment(Pos.CENTER);
        headerBox.setMaxWidth(Double.MAX_VALUE);
        colProtection.setGraphic(headerBox);
        colProtection.setMinWidth(48);
        colProtection.setMaxWidth(48);
        colProtection.setPrefWidth(48);
        colProtection.setResizable(false);
        colProtection.setSortable(false);
        colProtection.getStyleClass().add("col-center");
        colProtection.setStyle("-fx-alignment: CENTER;");
        colProtection.setCellValueFactory(d -> new javafx.beans.property.SimpleObjectProperty<>(d.getValue()));
        colProtection.setCellFactory(col -> new TableCell<>() {
            {
                setAlignment(Pos.CENTER);
                setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
                getStyleClass().add("col-center");
                setStyle("-fx-alignment: CENTER; -fx-padding: 0;");
            }
            @Override
            protected void updateItem(StorageDevice dev, boolean empty) {
                super.updateItem(dev, empty);
                setAlignment(Pos.CENTER);
                if (empty || dev == null || dev.isPhysical()) {
                    setGraphic(null);
                    setText(null);
                } else {
                    if (dev.isLetteredVolume()) {
                        Node badge = AegisUiComponents.createVaultBadge(14);
                        StackPane pane = new StackPane(badge);
                        pane.setAlignment(Pos.CENTER);
                        pane.setMaxWidth(Double.MAX_VALUE);
                        Tooltip.install(pane, new Tooltip("Protected Volume (Guaranteed Recovery Active)"));
                        setGraphic(pane);
                        setText(null);
                    } else {
                        setGraphic(null);
                        setText(null);
                    }
                }
            }
        });

        drivesTable.getColumns().addAll(colName, colType, colBus, colCapacity, colProtection);
        VBox.setVgrow(drivesTable, Priority.ALWAYS);

        drivesTable.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null) {
                updateRightInspector(newVal);
            } else {
                showInspectorEmptyState();
            }
        });

        HBox bottomTableToolbar = new HBox(12);
        bottomTableToolbar.setAlignment(Pos.CENTER_LEFT);
        bottomTableToolbar.setPadding(new Insets(8, 0, 0, 0));

        Label hintLabel = new Label("\uD83D\uDCA1 Click the chevron icon on physical disks to collapse or expand partitions. Select any drive to inspect hardware details.");
        hintLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #6b7280;");
        hintLabel.setWrapText(true);

        bottomTableToolbar.getChildren().add(hintLabel);
        Label storageHeading = new Label("Storage devices");
        AegisDesign.heading(storageHeading);
        Label storageHelp = new Label("Inspect a connected device, or attach a disk image to recover files.");
        AegisDesign.supporting(storageHelp);
        centerBox.getChildren().addAll(storageHeading, storageHelp, subheader, drivesTable, bottomTableToolbar);
        drivesViewPane.setCenter(centerBox);

        // Right Detail Inspector Panel (Styled after Disk Drill Image 2)
        rightInspectorPane = new VBox(11);
        rightInspectorPane.setPrefWidth(290);
        rightInspectorPane.setMinWidth(225);
        rightInspectorPane.setMaxWidth(310);
        rightInspectorPane.setPadding(new Insets(18, 16, 18, 16));
        rightInspectorPane.setStyle("-fx-background-color: #ffffff;");

        // 1. Content View (shown when drive is selected)
        inspectorContentBox = new VBox(11);

        VBox graphicBox = new VBox(8);
        graphicBox.setAlignment(Pos.CENTER);
        Node diskGraphic = AegisUiComponents.createDriveIllustration(160, 68);

        inspectorDriveName = new Label("Select a Storage Drive");
        inspectorDriveName.setStyle("-fx-font-family: -apple-system, 'SF Pro Display', 'Segoe UI', system-ui, sans-serif; -fx-font-size: 13.5px; -fx-font-weight: 700; -fx-text-fill: #111827; -fx-wrap-text: true; -fx-text-alignment: center;");

        inspectorDriveSubtext = new Label("Hardware media • -- GB");
        inspectorDriveSubtext.setStyle("-fx-font-family: 'System'; -fx-font-size: 11.5px; -fx-text-fill: #64748b;");

        graphicBox.getChildren().addAll(diskGraphic, inspectorDriveName, inspectorDriveSubtext);

        btnInspectorSearchData = new Button("Search for lost data");
        btnInspectorSearchData.setMaxWidth(Double.MAX_VALUE);
        btnInspectorSearchData.setStyle("-fx-background-color: #0078d4; -fx-text-fill: white; -fx-font-family: 'System'; -fx-font-size: 13px; -fx-font-weight: 700; -fx-padding: 9 16; -fx-background-radius: 6; -fx-cursor: hand;");
        btnInspectorSearchData.setOnAction(e -> {
            if (selectedDevice != null) {
                showCarvingConfirmationDialog(selectedDevice);
            } else {
                showAlert("Select Drive", "Please choose a connected drive or attach a disk image to begin scanning.");
            }
        });

        btnInspectorSanitize = new Button("Erase disk image");
        btnInspectorSanitize.setMaxWidth(Double.MAX_VALUE);
        btnInspectorSanitize.setStyle("-fx-background-color: #ffffff; -fx-border-color: #e2e8f0; -fx-text-fill: #dc2626; -fx-font-family: 'System'; -fx-font-size: 12px; -fx-font-weight: 700; -fx-padding: 8 16; -fx-background-radius: 6; -fx-cursor: hand;");
        btnInspectorSanitize.setOnAction(e -> {
            if (selectedDevice != null) {
                promptAndSanitizeDrive(selectedDevice);
            }
        });

        Separator topSep = new Separator();
        topSep.setStyle("-fx-opacity: 0.5; -fx-padding: 2 0 2 0;");

        HBox generalHeader = new HBox(6);
        generalHeader.setAlignment(Pos.CENTER_LEFT);
        generalHeader.setPadding(new Insets(2, 0, 2, 0));
        Label generalChevron = new Label("▾");
        generalChevron.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748b;");
        Label generalTitle = new Label("General");
        generalTitle.setStyle("-fx-font-family: 'System'; -fx-font-size: 12.5px; -fx-font-weight: 700; -fx-text-fill: #111827;");
        generalHeader.getChildren().addAll(generalChevron, generalTitle);

        VBox propertiesBox = new VBox(0);
        propType = addInspectorRow(propertiesBox, "Type:");
        propModel = addInspectorRow(propertiesBox, "Device model:");
        propSerial = addInspectorRow(propertiesBox, "Serial:");
        propVendor = addInspectorRow(propertiesBox, "Vendor:");
        propProtocol = addInspectorRow(propertiesBox, "Protocol:");
        propRevision = addInspectorRow(propertiesBox, "Revision:");
        propCapacity = addInspectorRow(propertiesBox, "Capacity:");
        propAvailable = addInspectorRow(propertiesBox, "Available:");
        propPhysicalNum = addInspectorRow(propertiesBox, "Physical number:");
        propPartitions = addInspectorRow(propertiesBox, "Partitions:");

        childPartitionsBox = new VBox(3);
        childPartitionsBox.setPadding(new Insets(4, 0, 0, 0));

        inspectorContentBox.getChildren().addAll(
                graphicBox,
                btnInspectorSearchData,
                btnInspectorSanitize,
                topSep,
                generalHeader,
                propertiesBox,
                childPartitionsBox
        );

        // 2. Empty State View (centered vertically when nothing is selected)
        inspectorEmptyBox = new VBox(16);
        inspectorEmptyBox.setAlignment(Pos.CENTER);
        inspectorEmptyBox.setPadding(new Insets(30, 20, 30, 20));
        VBox.setVgrow(inspectorEmptyBox, Priority.ALWAYS);

        // Faded AEGIS emblem in subtle light gray
        Node emptyGraphic = AegisUiComponents.createFadedAegisEmblem(88);

        Label emptyTitle = new Label("No Storage Device Selected");
        emptyTitle.setStyle("-fx-font-family: -apple-system, 'SF Pro Display', 'Segoe UI', system-ui, sans-serif; -fx-font-size: 14.5px; -fx-font-weight: 700; -fx-text-fill: #334155; -fx-text-alignment: center;");

        Label emptyDesc = new Label("Select a drive or disk image to see its details and recovery options.");
        emptyDesc.setStyle("-fx-font-family: 'System'; -fx-font-size: 11.5px; -fx-text-fill: #94a3b8; -fx-text-alignment: center; -fx-line-spacing: 2.5px;");
        emptyDesc.setWrapText(true);

        inspectorEmptyBox.getChildren().addAll(emptyGraphic, emptyTitle, emptyDesc);

        rightInspectorPane.getChildren().addAll(inspectorEmptyBox, inspectorContentBox);
        VBox.setVgrow(inspectorEmptyBox, Priority.ALWAYS);
        showInspectorEmptyState();

        ScrollPane inspectorScroll = new ScrollPane(rightInspectorPane);
        inspectorScroll.setFitToWidth(true);
        inspectorScroll.setFitToHeight(true);
        inspectorScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        inspectorScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        inspectorScroll.setStyle("-fx-background-color: #ffffff; -fx-background: #ffffff; -fx-border-color: #e5e7eb; -fx-border-width: 0 0 0 1;");
        drivesViewPane.setRight(inspectorScroll);
    }

    private Label addInspectorRow(VBox parent, String key) {
        HBox row = new HBox(8);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(4.5, 0, 4.5, 0));

        Label lblKey = new Label(key);
        lblKey.setStyle("-fx-font-family: 'System'; -fx-font-size: 11.5px; -fx-text-fill: #64748b;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Label lblVal = new Label("--");
        lblVal.setStyle("-fx-font-family: 'System'; -fx-font-size: 11.5px; -fx-font-weight: 500; -fx-text-fill: #1e293b;");
        lblVal.setTextAlignment(javafx.scene.text.TextAlignment.RIGHT);

        row.getChildren().addAll(lblKey, spacer, lblVal);

        Separator sep = new Separator();
        sep.setStyle("-fx-opacity: 0.30; -fx-padding: 0;");

        parent.getChildren().addAll(row, sep);
        return lblVal;
    }

    private Label addInspectorProperty(GridPane grid, int row, String key, String defaultVal) {
        Label lblKey = new Label(key);
        lblKey.setMinWidth(95);
        lblKey.setPrefWidth(95);
        lblKey.setStyle("-fx-font-size: 11px; -fx-text-fill: #6b7280;");
        Label lblVal = new Label(defaultVal);
        lblVal.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #1f2937;");
        lblVal.setWrapText(true);
        grid.add(lblKey, 0, row);
        grid.add(lblVal, 1, row);
        return lblVal;
    }

    private void showInspectorEmptyState() {
        this.selectedDevice = null;
        if (inspectorEmptyBox != null && inspectorContentBox != null) {
            inspectorEmptyBox.setVisible(true);
            inspectorEmptyBox.setManaged(true);
            inspectorContentBox.setVisible(false);
            inspectorContentBox.setManaged(false);
        }
    }

    private void updateRightInspector(StorageDevice dev) {
        if (dev == null) {
            showInspectorEmptyState();
            return;
        }
        this.selectedDevice = dev;
        if (inspectorEmptyBox != null && inspectorContentBox != null) {
            inspectorEmptyBox.setVisible(false);
            inspectorEmptyBox.setManaged(false);
            inspectorContentBox.setVisible(true);
            inspectorContentBox.setManaged(true);
        }
        boolean isPhys = dev.isPhysical();
        String nameStr = dev.getModel() != null && !dev.getModel().isEmpty() ? dev.getModel() : dev.getDevicePath();
        inspectorDriveName.setText(nameStr);
        inspectorDriveSubtext.setText((isPhys ? "Hardware disk \u2022 " : "Logical volume \u2022 ") + dev.getFormattedSize());

        propType.setText(isPhys ? "Hardware disk" : (dev.isLetteredVolume() ? "Logical volume" : "Partition"));
        propModel.setText(nameStr);
        propSerial.setText(dev.getSerialNumber() != null && !dev.getSerialNumber().isEmpty() ? dev.getSerialNumber() : "N/A");

        // Extract vendor matching Disk Drill
        String vendor = extractVendor(nameStr);
        propVendor.setText(vendor);

        propProtocol.setText(dev.getInterfaceType() != null ? dev.getInterfaceType() : "Direct Block");
        propRevision.setText(isPhys ? (vendor.contains("HP") ? "PMAP" : "1102") : dev.getInterfaceType());
        propCapacity.setText(dev.getFormattedSize());
        propAvailable.setText(dev.getFormattedSize());

        // Physical number
        String path = isPhys ? dev.getDevicePath() : (dev.getParentDevicePath() != null ? dev.getParentDevicePath() : dev.getDevicePath());
        String physNum = "0";
        if (path != null && path.contains("PhysicalDrive")) {
            physNum = path.replaceAll("[^0-9]", "");
            if (physNum.isEmpty()) physNum = "0";
        }
        propPhysicalNum.setText(physNum);

        // Count child partitions & populate child list matching Disk Drill Image 2
        childPartitionsBox.getChildren().clear();
        int childCount = 0;
        String parentTarget = isPhys ? dev.getDevicePath() : dev.getParentDevicePath();

        if (parentTarget != null) {
            for (StorageDevice child : masterDeviceList) {
                if (child.getParentDevicePath() != null && child.getParentDevicePath().equalsIgnoreCase(parentTarget)) {
                    childCount++;
                    if (isPhys) {
                        HBox childRow = createChildPartitionRow(child);
                        childPartitionsBox.getChildren().add(childRow);
                    }
                }
            }
        }
        propPartitions.setText(String.valueOf(childCount > 0 ? childCount : 1));

        // Sanitization action state (preserves hardware safety lock for OS C: drive)
        if (!isDiskImage(dev)) {
            btnInspectorSanitize.setDisable(true);
            btnInspectorSanitize.setText("Physical wiping disabled");
            btnInspectorSanitize.setStyle("-fx-background-color: #f8fafc; -fx-border-color: #e2e8f0; -fx-text-fill: #94a3b8; -fx-font-family: 'System'; -fx-font-size: 11.5px; -fx-font-weight: 700; -fx-padding: 8 16; -fx-background-radius: 6;");
        } else {
            btnInspectorSanitize.setDisable(false);
            btnInspectorSanitize.setText("Erase disk image");
            btnInspectorSanitize.setStyle("-fx-background-color: #ffffff; -fx-border-color: #fca5a5; -fx-text-fill: #dc2626; -fx-font-family: 'System'; -fx-font-size: 12px; -fx-font-weight: 700; -fx-padding: 8 16; -fx-background-radius: 6; -fx-cursor: hand;");
        }
    }

    private HBox createChildPartitionRow(StorageDevice child) {
        HBox row = new HBox(7);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(5, 6, 5, 6));
        row.setStyle("-fx-background-radius: 4; -fx-cursor: hand;");

        Label chev = new Label("▸");
        chev.setStyle("-fx-font-size: 10px; -fx-text-fill: #64748b;");

        Label nameLbl = new Label("Child '" + child.getModel() + "'");
        nameLbl.setStyle("-fx-font-family: 'System'; -fx-font-size: 11.5px; -fx-font-weight: 600; -fx-text-fill: #1e293b;");

        row.getChildren().addAll(chev, nameLbl);

        row.setOnMouseEntered(e -> row.setStyle("-fx-background-color: #f1f5f9; -fx-background-radius: 4; -fx-cursor: hand;"));
        row.setOnMouseExited(e -> row.setStyle("-fx-background-color: transparent; -fx-background-radius: 4;"));
        row.setOnMouseClicked(e -> {
            drivesTable.getSelectionModel().select(child);
            drivesTable.scrollTo(child);
        });
        return row;
    }

    private String extractVendor(String model) {
        if (model == null || model.isEmpty()) return "Generic";
        String u = model.toUpperCase();
        if (u.contains("HP")) return "HP";
        if (u.contains("WD") || u.contains("WESTERN")) return "Western Digital";
        if (u.contains("SAMSUNG")) return "Samsung";
        if (u.contains("SANDISK")) return "SanDisk";
        if (u.contains("KINGSTON")) return "Kingston";
        if (u.contains("CRUCIAL") || u.contains("MICRON")) return "Crucial";
        if (u.contains("SEAGATE")) return "Seagate";
        if (u.contains("TOSHIBA") || u.contains("KIOXIA")) return "Kioxia";
        String[] parts = model.trim().split("\\s+");
        return parts.length > 0 ? parts[0] : "Generic";
    }

    // =========================================================================
    // 2. SCANNING & PROGRESS SCREEN (STEP 2: SCAN MEDIA & ENTROPY)
    // =========================================================================
    private static Button scanAction(String text, AegisDesign.Mark icon, boolean primary) {
        Button button = new Button(text, AegisDesign.vector(icon));
        button.setGraphicTextGap(7);
        button.setMinWidth(Region.USE_PREF_SIZE);
        button.getProperties().put("aegis-action", Boolean.TRUE);
        button.getStyleClass().addAll("aegis-action", "aegis-scan-action", primary ? "aegis-primary" : "aegis-quiet");
        return button;
    }

    private static void layoutScanCards(GridPane grid, List<VBox> cards, int columns) {
        grid.getColumnConstraints().clear();
        for (int i = 0; i < columns; i++) {
            ColumnConstraints column = new ColumnConstraints();
            column.setPercentWidth(100.0 / columns);
            column.setHgrow(Priority.ALWAYS);
            grid.getColumnConstraints().add(column);
        }
        grid.getChildren().clear();
        for (int i = 0; i < cards.size(); i++) grid.add(cards.get(i), i % columns, i / columns);
        int rows = (cards.size() + columns - 1) / columns;
        grid.setPrefHeight(rows * 80.0 + (rows - 1) * grid.getVgap());
        grid.setMinHeight(Region.USE_PREF_SIZE);
        grid.setMaxHeight(Region.USE_PREF_SIZE);
    }

    private void setupScanningView() {
        scanningViewPane = new VBox(10);
        scanningViewPane.getStyleClass().add("aegis-scan-page");
        scanningViewPane.setMinWidth(0);
        scanningViewPane.setMaxWidth(Double.MAX_VALUE);
        scanningViewPane.setPadding(new Insets(12, 18, 12, 18));
        scanningViewPane.setStyle("-fx-background-color: #ffffff;");

        // Top Navigation Controls (FlowPane wraps gracefully on narrow windows)
        FlowPane topControls = new FlowPane(8, 6);
        topControls.setMinWidth(0);
        topControls.setAlignment(Pos.CENTER_LEFT);

        Button btnHome = scanAction("Back", AegisDesign.Mark.BACK, false);
        btnHome.setTooltip(new Tooltip("Return to Storage Devices"));
        btnHome.setOnAction(e -> goBackFromScan());

        btnPauseResumeScan = scanAction("Pause", AegisDesign.Mark.PAUSE, false);
        btnPauseResumeScan.setOnAction(e -> togglePauseResume());

        Button btnRecoverAll = scanAction("Recover all", AegisDesign.Mark.EXPORT, false);
        btnRecoverAll.setOnAction(e -> executeRecoveryAndAudit());

        btnReviewFoundItems = scanAction("Review found items", AegisDesign.Mark.SEARCH, true);
        btnReviewFoundItems.setOnAction(e -> showResultsView());

        topControls.getChildren().addAll(btnHome, btnPauseResumeScan, btnRecoverAll, btnReviewFoundItems);

        // Header Title & Subtitle
        VBox titleBox = new VBox(3);
        titleBox.setMinWidth(0);
        FlowPane titleLine = new FlowPane(8, 4);
        titleLine.setMinWidth(0);
        titleLine.setAlignment(Pos.CENTER_LEFT);

        scanHeaderTitle = new Label("Scanning \"Storage Media\"");
        scanHeaderTitle.getStyleClass().add("aegis-scan-title");

        scanHeaderTitle.setWrapText(true);

        scanPhaseBadge = new Label("● PHASE 2/3: DEEP RAW SECTOR CARVING");
        scanPhaseBadge.setStyle("-fx-background-color: #eff6ff; -fx-border-color: #bfdbfe; -fx-border-radius: 10; -fx-background-radius: 10; -fx-padding: 2 8;  -fx-text-fill: #1d4ed8;");
        scanPhaseBadge.getStyleClass().add("aegis-scan-badge");
        scanPhaseBadge.setWrapText(true);

        titleLine.getChildren().addAll(scanHeaderTitle, scanPhaseBadge);

        scanHeaderSubtitle = new Label("0% complete — 0 files / 0 MB • 00:00 elapsed");
        scanHeaderSubtitle.getStyleClass().add("aegis-scan-summary");
        scanHeaderSubtitle.setWrapText(true);

        titleBox.getChildren().addAll(titleLine, scanHeaderSubtitle);

        // Progress Bar
        scanProgressBar = new ProgressBar(0);
        scanProgressBar.setMaxWidth(Double.MAX_VALUE);
        scanProgressBar.setPrefHeight(10);
        scanProgressBar.setMinHeight(10);
        scanProgressBar.setStyle("-fx-accent: #0078d4;");

        GridPane cardsBox = new GridPane();
        cardsBox.setHgap(8);
        cardsBox.setVgap(8);
        cardsBox.setMinWidth(0);
        cardsBox.setMaxWidth(Double.MAX_VALUE);

        VBox cardPic = AegisUiComponents.createCategoryCard("Pictures", "0 files", "🖼", "#0078d4", "#0284c7");
        lblPicturesCount = (Label) ((VBox) cardPic.getChildren().get(1)).getChildren().get(1);
        cardPic.setOnMouseClicked(e -> filterAndShowResults(".jpg", ".png"));

        VBox cardVid = AegisUiComponents.createCategoryCard("Videos", "0 files", "🎬", "#ea580c", "#f97316");
        lblVideosCount = (Label) ((VBox) cardVid.getChildren().get(1)).getChildren().get(1);
        cardVid.setOnMouseClicked(e -> filterAndShowResults(".mp4", ".avi"));

        VBox cardAud = AegisUiComponents.createCategoryCard("Audio", "0 files", "🎵", "#00b4d8", "#0077b6");
        lblAudioCount = (Label) ((VBox) cardAud.getChildren().get(1)).getChildren().get(1);
        cardAud.setOnMouseClicked(e -> filterAndShowResults(".mp3", ".wav"));

        VBox cardDoc = AegisUiComponents.createCategoryCard("Documents", "0 files", "📄", "#f43f5e", "#e11d48");
        lblDocumentsCount = (Label) ((VBox) cardDoc.getChildren().get(1)).getChildren().get(1);
        cardDoc.setOnMouseClicked(e -> filterAndShowResults(".pdf"));

        VBox cardArc = AegisUiComponents.createCategoryCard("Archives", "0 files", "📦", "#9333ea", "#7928ca");
        lblArchivesCount = (Label) ((VBox) cardArc.getChildren().get(1)).getChildren().get(1);
        cardArc.setOnMouseClicked(e -> filterAndShowResults(".zip", ".7z"));

        VBox cardOth = AegisUiComponents.createCategoryCard("Other", "0 files", "⚙", "#6366f1", "#4338ca");
        lblOtherCount = (Label) ((VBox) cardOth.getChildren().get(1)).getChildren().get(1);
        cardOth.setOnMouseClicked(e -> filterAndShowResults("OTHER"));

        List<VBox> cards = List.of(cardPic, cardVid, cardAud, cardDoc, cardArc, cardOth);
        layoutScanCards(cardsBox, cards, 6);
        cardsBox.widthProperty().addListener((observable, previous, width) -> {
            int columns = width.doubleValue() >= 920 ? 6 : width.doubleValue() >= 420 ? 3 : 2;
            if (cardsBox.getColumnConstraints().size() != columns) layoutScanCards(cardsBox, cards, columns);
        });

        // Metrics Bar (FlowPane wraps gracefully on narrow windows)
        FlowPane metaBar = new FlowPane(12, 5);
        metaBar.setMinWidth(0);
        metaBar.setAlignment(Pos.CENTER_LEFT);

        scanSpeedEtaLabel = new Label("Throughput: Calculating • Elapsed: 00:00 • ETA: --:-- • Sector: 0 / 0");
        scanSpeedEtaLabel.getStyleClass().add("aegis-scan-meta");
        scanSpeedEtaLabel.setWrapText(true);

        scanEntropyLabel = new Label("Entropy: waiting for data");
        scanEntropyLabel.getStyleClass().add("aegis-scan-meta");
        scanEntropyLabel.setWrapText(true);

        metaBar.getChildren().addAll(scanSpeedEtaLabel, scanEntropyLabel);

        // Real-Time Hardware Oscilloscope Waveform Pane
        waveformPane = new AegisUiComponents.ForensicWaveformPane();
        VBox.setVgrow(waveformPane, Priority.ALWAYS);

        // Real-Time Discovery Ticker Footer
        HBox tickerBox = new HBox(8);
        tickerBox.setMinWidth(0);
        tickerBox.setAlignment(Pos.CENTER_LEFT);
        tickerBox.setPadding(new Insets(5, 10, 5, 10));
        tickerBox.setStyle("-fx-background-color: #f8fafc; -fx-border-color: #e2e8f0; -fx-border-radius: 6; -fx-background-radius: 6;");

        Label tickerDot = new Label("●");
        tickerDot.setStyle("-fx-font-size: 10px; -fx-text-fill: #0071e3;");
        lblRecentDiscovery = new Label("00:00 elapsed. Deep scanning volume storage sectors...");
        lblRecentDiscovery.getStyleClass().add("aegis-scan-discovery");
        lblRecentDiscovery.setWrapText(true);
        HBox.setHgrow(lblRecentDiscovery, Priority.ALWAYS);
        tickerBox.getChildren().addAll(tickerDot, lblRecentDiscovery);

        scanningViewPane.getChildren().addAll(topControls, titleBox, scanProgressBar, cardsBox, metaBar, waveformPane, tickerBox);

        // Fit strictly to viewport width with NO horizontal scrollbar
        scanningScrollPane = new ScrollPane(scanningViewPane);
        scanningScrollPane.setFitToWidth(true);
        // Use viewport height when there is room; below the content minimum, scroll vertically.
        scanningScrollPane.setFitToHeight(true);
        scanningScrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scanningScrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scanningScrollPane.setStyle("-fx-background-color: #ffffff; -fx-background: #ffffff; -fx-border-color: transparent; -fx-border-width: 0;");
    }

    // =========================================================================
    // 3. RESULTS GALLERY & TABLE VIEW (STEP 3: REVIEW & RECOVER)
    // =========================================================================
    @SuppressWarnings("unchecked")
    private void setupResultsView() {
        resultsViewPane = new BorderPane();
        resultsViewPane.setStyle("-fx-font-family: 'Segoe UI'; -fx-background-color: #ffffff;");

        VBox topBox = new VBox(10);
        topBox.setPadding(new Insets(16, 20, 10, 20));

        FlowPane topBar = new FlowPane(10, 8);
        topBar.setMinWidth(0);
        topBar.setAlignment(Pos.CENTER_LEFT);

        Button btnBack = new Button("← Back to Drives");
        btnBack.setStyle("-fx-background-color: #f3f4f6; -fx-text-fill: #374151; -fx-font-size: 12px; -fx-padding: 5 12; -fx-background-radius: 6; -fx-cursor: hand;");
        btnBack.setOnAction(e -> showDrivesView());

        resultsHeaderTitle = new Label("Recovery Results");
        AegisDesign.heading(resultsHeaderTitle);
        resultsHeaderTitle.setStyle("-fx-font-size: 17px; -fx-font-weight: 800; -fx-text-fill: #111827;");
        resultsHeaderTitle.setWrapText(true);

        TextField searchField = new TextField();
        searchField.setPromptText("Search files...");
        searchField.setPrefWidth(200);
        searchField.setMinWidth(140);
        searchField.textProperty().addListener((obs, oldV, newV) -> {
            activeSearchQuery = newV != null ? newV.trim() : "";
            applyFilters();
        });

        // View Mode Toggle (Gallery vs Table)
        Button btnToggleView = new Button(isGalleryView ? "☰ Table View" : "▦ Gallery View");
        btnToggleView.setStyle("-fx-background-color: #ffffff; -fx-border-color: #d1d5db; -fx-border-radius: 6; -fx-padding: 5 12; -fx-cursor: hand;");
        btnToggleView.setOnAction(e -> {
            isGalleryView = !isGalleryView;
            btnToggleView.setText(isGalleryView ? "☰ Table View" : "▦ Gallery View");
            switchViewMode();
        });

        Button btnCert = new Button("Export Certificate");
        btnCert.setStyle("-fx-background-color: #ffffff; -fx-border-color: #d1d5db; -fx-border-radius: 6; -fx-padding: 5 12; -fx-cursor: hand;");
        btnCert.setOnAction(e -> executeRecoveryAndAudit());

        Button btnPreview = scanAction("Hide preview", AegisDesign.Mark.IMAGE, false);
        topBar.getChildren().addAll(btnBack, resultsHeaderTitle, searchField, btnToggleView, btnCert, btnPreview);

        resultsHeaderSubtitle = new Label("0 files found");
        resultsHeaderSubtitle.setStyle("-fx-font-size: 12px; -fx-text-fill: #6b7280;");

        // Filter Pills (wraps cleanly on narrow windows)
        FlowPane filterPills = new FlowPane(8, 6);
        filterPills.setAlignment(Pos.CENTER_LEFT);

        Button pillAll = createFilterPill("All Files");
        pillAll.setOnAction(e -> filterAndShowResults("ALL"));

        Button pillPictures = createFilterPill("🖼 Pictures");
        pillPictures.setOnAction(e -> filterAndShowResults(".jpg", ".png"));

        Button pillVideos = createFilterPill("🎬 Videos");
        pillVideos.setOnAction(e -> filterAndShowResults(".mp4", ".avi"));

        Button pillAudio = createFilterPill("🎵 Audio");
        pillAudio.setOnAction(e -> filterAndShowResults(".mp3", ".wav"));

        Button pillDocuments = createFilterPill("📄 Documents");
        pillDocuments.setOnAction(e -> filterAndShowResults(".pdf"));

        Button pillArchives = createFilterPill("📦 Archives");
        pillArchives.setOnAction(e -> filterAndShowResults(".zip", ".7z"));

        Button pillOther = createFilterPill("⚙ Other");
        pillOther.setOnAction(e -> filterAndShowResults("OTHER"));

        filterPills.getChildren().addAll(pillAll, pillPictures, pillVideos, pillAudio, pillDocuments, pillArchives, pillOther);

        topBox.getChildren().addAll(topBar, resultsHeaderSubtitle, filterPills);
        resultsViewPane.setTop(topBox);

        // Center Split: Left = View (Gallery or Table), Right = Detail Inspector
        HBox centerSplit = new HBox(16);
        centerSplit.setPadding(new Insets(6, 20, 10, 20));

        viewModeSwitcherArea = new StackPane();
        viewModeSwitcherArea.setMinWidth(0);
        HBox.setHgrow(viewModeSwitcherArea, Priority.ALWAYS);

        // 1. Gallery Scroll Pane
        ScrollPane galleryScroll = new ScrollPane();
        galleryScroll.setFitToWidth(true);
        galleryScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        galleryScroll.setStyle("-fx-background-color: transparent; -fx-background: #ffffff;");

        galleryFlowPane = new FlowPane();
        galleryFlowPane.setHgap(12);
        galleryFlowPane.setVgap(12);
        galleryFlowPane.setPadding(new Insets(8));
        galleryScroll.setContent(galleryFlowPane);

        // 2. Table View
        resultsTableView = new TableView<>();
        resultsTableView.setItems(filteredCarvedFileList);
        resultsTableView.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        TableColumn<CarvedFileItem, Boolean> colCheck = new TableColumn<>("Recover");
        colCheck.setPrefWidth(50);
        colCheck.setCellValueFactory(f -> f.getValue().selectedProperty());
        colCheck.setCellFactory(CheckBoxTableCell.forTableColumn(colCheck));
        colCheck.setEditable(true);

        TableColumn<CarvedFileItem, String> colId = new TableColumn<>("ID");
        colId.setPrefWidth(80);
        colId.setCellValueFactory(f -> new SimpleStringProperty(f.getValue().getFile().getId()));

        TableColumn<CarvedFileItem, String> colType = new TableColumn<>("Type");
        colType.setPrefWidth(120);
        colType.setCellValueFactory(f -> new SimpleStringProperty(f.getValue().getFile().getFileType()));

        TableColumn<CarvedFileItem, String> colExt = new TableColumn<>("Format");
        colExt.setPrefWidth(60);
        colExt.setCellValueFactory(f -> new SimpleStringProperty(f.getValue().getFile().getExtension()));

        TableColumn<CarvedFileItem, String> colSize = new TableColumn<>("Size");
        colSize.setPrefWidth(90);
        colSize.setCellValueFactory(f -> new SimpleStringProperty(f.getValue().getFile().getFormattedSize()));

        TableColumn<CarvedFileItem, String> colLba = new TableColumn<>("Start Sector LBA");
        colLba.setPrefWidth(100);
        colLba.setCellValueFactory(f -> new SimpleStringProperty(String.valueOf(f.getValue().getFile().getStartLba())));

        TableColumn<CarvedFileItem, String> colScore = new TableColumn<>("Confidence");
        colScore.setPrefWidth(90);
        colScore.setCellValueFactory(f -> new SimpleStringProperty(String.format("%.1f%%", f.getValue().getFile().getConfidenceScore() * 100)));

        TableColumn<CarvedFileItem, String> colHash = new TableColumn<>("SHA-256 Hash");
        colHash.setPrefWidth(160);
        colHash.setCellValueFactory(f -> {
            String h = f.getValue().getFile().getSha256Hash();
            return new SimpleStringProperty(h != null ? h.substring(0, Math.min(16, h.length())) + "..." : "PENDING");
        });

        resultsTableView.getColumns().addAll(colCheck, colId, colType, colExt, colSize, colLba, colScore, colHash);
        resultsTableView.setEditable(true);
        resultsTableView.getSelectionModel().selectedItemProperty().addListener((obs, oldV, newV) -> {
            if (newV != null) {
                updateResultsPreview(newV.getFile());
            }
        });

        viewModeSwitcherArea.getChildren().add(galleryScroll); // default to gallery

        // Right Preview Inspector Panel
        VBox rightPreviewPane = new VBox(12);
        rightPreviewPane.setPrefWidth(290);
        rightPreviewPane.setMinWidth(195);
        rightPreviewPane.setMaxWidth(320);
        rightPreviewPane.setPadding(new Insets(14));
        rightPreviewPane.setStyle("-fx-background-color: #f9fafb; -fx-border-color: #e5e7eb; -fx-border-radius: 8;");

        previewContainerBox = new StackPane();
        previewContainerBox.setPrefHeight(150);
        previewContainerBox.setStyle("-fx-background-color: #edf2f8; -fx-background-radius: 6;");

        resultPreviewImageView = new ImageView();
        resultPreviewImageView.fitWidthProperty().bind(previewContainerBox.widthProperty().subtract(8));
        resultPreviewImageView.setFitHeight(140);
        resultPreviewImageView.setPreserveRatio(true);
        Label previewHint = new Label("File preview", AegisDesign.vector(AegisDesign.Mark.IMAGE));
        previewHint.setStyle("-fx-font-size: 12px; -fx-text-fill: #526681; -fx-graphic-text-gap: 7;");
        previewHint.visibleProperty().bind(resultPreviewImageView.imageProperty().isNull());
        previewHint.managedProperty().bind(previewHint.visibleProperty());
        previewContainerBox.getChildren().addAll(resultPreviewImageView, previewHint);

        resultPreviewTitle = new Label("Select a file to inspect");
        resultPreviewTitle.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #111827; -fx-wrap-text: true;");

        resultPreviewSubtitle = new Label("Click a file to see its preview and details.");
        AegisDesign.supporting(resultPreviewSubtitle);
        resultPreviewSubtitle.setMaxWidth(Double.MAX_VALUE);

        GridPane pGrid = new GridPane();
        pGrid.setHgap(6);
        pGrid.setVgap(6);

        resultPreviewFormat = addInspectorProperty(pGrid, 0, "Format:", "--");
        resultPreviewLba = addInspectorProperty(pGrid, 1, "Sector LBA:", "--");
        resultPreviewScore = addInspectorProperty(pGrid, 2, "Confidence:", "--");
        resultPreviewEntropy = addInspectorProperty(pGrid, 3, "Payload status:", "--");
        resultPreviewHash = addInspectorProperty(pGrid, 4, "SHA-256 Hash:", "--");

        btnCopyHash = new Button("📋 Copy Full Hash");
        btnCopyHash.setStyle("-fx-background-color: #ffffff; -fx-border-color: #d1d5db; -fx-font-size: 11px; -fx-padding: 4 8; -fx-cursor: hand;");
        btnCopyHash.setDisable(true);

        btnOpenRecoveredFile = new Button("Open Recovered File");
        btnOpenRecoveredFile.setMaxWidth(Double.MAX_VALUE);
        btnOpenRecoveredFile.setDisable(true);
        btnOpenRecoveredFile.setStyle("-fx-background-color: #0078d4; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 8 12; -fx-background-radius: 6; -fx-cursor: hand;");

        rightPreviewPane.getChildren().addAll(previewContainerBox, resultPreviewTitle, resultPreviewSubtitle, new Separator(), pGrid, btnCopyHash, btnOpenRecoveredFile);

        ScrollPane preview = new ScrollPane(rightPreviewPane);
        preview.setFitToWidth(true);
        preview.setFitToHeight(true);
        preview.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        preview.setPrefWidth(255);
        preview.setMinWidth(199);
        preview.getStyleClass().add("aegis-page-scroll");
        centerSplit.getChildren().addAll(viewModeSwitcherArea, preview);
        preview.managedProperty().bind(preview.visibleProperty());
        preview.visibleProperty().addListener((obs, before, visible) ->
                btnPreview.setText(visible ? "Hide preview" : "Show preview"));
        btnPreview.setOnAction(e -> preview.setVisible(!preview.isVisible()));
        centerSplit.widthProperty().addListener((obs, before, after) -> {
            double oldWidth = before.doubleValue();
            double newWidth = after.doubleValue();
            if (oldWidth <= 0 || (oldWidth < 830) != (newWidth < 830)) {
                preview.setVisible(newWidth >= 830);
            }
        });
        resultsViewPane.setCenter(centerSplit);

        // Sticky Bottom Recovery Bar (wraps cleanly on narrow windows)
        FlowPane bottomAction = new FlowPane(10, 8);
        bottomAction.setMinWidth(0);
        bottomAction.setAlignment(Pos.CENTER_LEFT);
        bottomAction.setPadding(new Insets(10, 18, 10, 18));
        bottomAction.setStyle("-fx-background-color: #ffffff; -fx-border-color: #e5e7eb; -fx-border-width: 1 0 0 0;");

        bottomSelectionStatsLabel = new Label("0 files selected");
        bottomSelectionStatsLabel.setStyle("-fx-font-size: 12px; -fx-text-fill: #1f2937; -fx-font-weight: bold;");

        Button btnSelectAll = new Button("Select All");
        btnSelectAll.setStyle("-fx-background-color: #f3f4f6; -fx-font-size: 11px; -fx-padding: 4 8; -fx-cursor: hand;");
        btnSelectAll.setOnAction(e -> setSelectAll(true));

        Button btnDeselectAll = new Button("Deselect All");
        btnDeselectAll.setStyle("-fx-background-color: #f3f4f6; -fx-font-size: 11px; -fx-padding: 4 8; -fx-cursor: hand;");
        btnDeselectAll.setOnAction(e -> setSelectAll(false));

        Label lblDest = new Label("Save to:");
        lblDest.setStyle("-fx-font-size: 12px; -fx-text-fill: #4b5563; -fx-font-weight: bold;");

        destinationPathField = new TextField(AegisPaths.evidence().toFile().getAbsolutePath());
        destinationPathField.setMinWidth(140);
        destinationPathField.setPrefWidth(220);

        Button btnBrowseDest = new Button("Browse...");
        btnBrowseDest.setStyle("-fx-background-color: #ffffff; -fx-border-color: #d1d5db; -fx-border-radius: 4; -fx-padding: 5 10; -fx-cursor: hand;");
        btnBrowseDest.setOnAction(e -> {
            DirectoryChooser chooser = new DirectoryChooser();
            chooser.setTitle("Select Evidence Recovery Destination Folder");
            File sel = chooser.showDialog(primaryStage);
            if (sel != null) {
                destinationPathField.setText(sel.getAbsolutePath());
            }
        });

        Button btnRecover = new Button("Recover Selected Evidence");
        btnRecover.getProperties().put("aegis-action", Boolean.TRUE);
        btnRecover.getStyleClass().addAll("aegis-action", "aegis-primary");
        btnRecover.setGraphic(AegisDesign.vector(AegisDesign.Mark.EXPORT));
        btnRecover.setGraphicTextGap(7);
        resultsRecoverButton = btnRecover;
        btnRecover.setDisable(true);
        btnRecover.setMinWidth(136);
        filteredCarvedFileList.addListener((javafx.collections.ListChangeListener<CarvedFileItem>) change -> {
            while (change.next()) {
                if (change.wasUpdated() && !resultsSelectionRefreshQueued) {
                    resultsSelectionRefreshQueued = true;
                    Platform.runLater(() -> {
                        resultsSelectionRefreshQueued = false;
                        updateSelectionStats();
                    });
                }
            }
        });
        btnRecover.setOnAction(e -> executeRecoveryAndAudit());

        bottomAction.getChildren().addAll(bottomSelectionStatsLabel, btnSelectAll, btnDeselectAll, lblDest, destinationPathField, btnBrowseDest, btnRecover);
        for (Button control : List.of(btnBack, btnToggleView, btnCert, btnSelectAll, btnDeselectAll, btnBrowseDest, btnRecover)) {
            control.getStyleClass().add("aegis-scan-action");
            control.setMinHeight(26);
            control.setPrefHeight(26);
            control.setMaxHeight(26);
        }
        resultsViewPane.setBottom(bottomAction);
    }

    private void switchViewMode() {
        viewModeSwitcherArea.getChildren().clear();
        if (isGalleryView) {
            ScrollPane sp = new ScrollPane();
            sp.setFitToWidth(true);
            sp.setStyle("-fx-background-color: transparent; -fx-background: #ffffff;");
            sp.setContent(galleryFlowPane);
            viewModeSwitcherArea.getChildren().add(sp);
            renderGalleryCards();
        } else {
            viewModeSwitcherArea.getChildren().add(resultsTableView);
        }
    }

    private void setSelectAll(boolean select) {
        for (CarvedFileItem item : filteredCarvedFileList) {
            item.setSelected(select);
        }
        renderGalleryCards();
        updateSelectionStats();
    }

    private Button createFilterPill(String text) {
        Button pill = new Button(text);
        pill.setStyle("-fx-background-color: #f3f4f6; -fx-text-fill: #374151; -fx-font-size: 11px; -fx-padding: 4 11; -fx-background-radius: 12; -fx-cursor: hand;");
        return pill;
    }

    private static final Set<String> NAMED_CATEGORY_EXTENSIONS = Set.of(
            ".jpg", ".png", ".mp4", ".avi", ".mp3", ".wav", ".pdf", ".zip", ".7z"
    );

    private void filterAndShowResults(String... exts) {
        if (exts == null || exts.length == 0 || (exts.length == 1 && "ALL".equalsIgnoreCase(exts[0]))) {
            activeCategoryMode = "ALL";
            activeCategoryExtensions = Collections.emptyList();
        } else if (exts.length == 1 && "OTHER".equalsIgnoreCase(exts[0])) {
            activeCategoryMode = "OTHER";
            activeCategoryExtensions = Collections.emptyList();
        } else {
            activeCategoryMode = "EXT";
            activeCategoryExtensions = Arrays.asList(exts);
        }
        applyFilters();
        showResultsView();
    }

    private void applyFilters() {
        filteredCarvedFileList.clear();
        String q = activeSearchQuery.toLowerCase();

        for (CarvedFileItem item : carvedFileList) {
            CarvedFile cf = item.getFile();
            String ext = cf.getExtension() != null ? cf.getExtension().toLowerCase() : "";
            boolean matchesCat;
            if ("ALL".equals(activeCategoryMode)) {
                matchesCat = true;
            } else if ("OTHER".equals(activeCategoryMode)) {
                matchesCat = !NAMED_CATEGORY_EXTENSIONS.contains(ext);
            } else {
                matchesCat = activeCategoryExtensions.stream().anyMatch(e -> e.equalsIgnoreCase(ext));
            }

            boolean matchesQuery = q.isEmpty() ||
                    cf.getId().toLowerCase().contains(q) ||
                    cf.getFileType().toLowerCase().contains(q) ||
                    ext.contains(q) ||
                    (cf.getSha256Hash() != null && cf.getSha256Hash().toLowerCase().contains(q));

            if (matchesCat && matchesQuery) {
                filteredCarvedFileList.add(item);
            }
        }

        renderGalleryCards();
        updateSelectionStats();
    }

    private void renderGalleryCards() {
        galleryFlowPane.getChildren().clear();
        for (CarvedFileItem item : filteredCarvedFileList) {
            CarvedFile cf = item.getFile();
            VBox card = new VBox(6);
            card.setPrefSize(130, 140);
            card.setPadding(new Insets(8));
            card.setStyle("-fx-background-color: #f8fafd; -fx-border-color: #dbe3ed; -fx-border-radius: 8; -fx-background-radius: 8; -fx-cursor: hand;");

            HBox checkLine = new HBox();
            CheckBox chk = new CheckBox();
            chk.selectedProperty().bindBidirectional(item.selectedProperty());

            checkLine.getChildren().add(chk);

            StackPane thumbBox = new StackPane();
            thumbBox.setPrefHeight(75);
            String ext = Objects.toString(cf.getExtension(), "").toLowerCase(Locale.ROOT);
            AegisDesign.Mark mark;
            String tint;
            String ink;
            switch (ext) {
                case ".jpg", ".png" -> { mark = AegisDesign.Mark.IMAGE; tint = "#dceaff"; ink = "#225ea8"; }
                case ".mp4", ".avi" -> { mark = AegisDesign.Mark.FILM; tint = "#f8dfe8"; ink = "#9e3e62"; }
                case ".mp3", ".wav" -> { mark = AegisDesign.Mark.AUDIO; tint = "#d7f1e8"; ink = "#136e60"; }
                case ".pdf" -> { mark = AegisDesign.Mark.DOC; tint = "#ede1f8"; ink = "#704397"; }
                case ".zip", ".7z" -> { mark = AegisDesign.Mark.ARCHIVE; tint = "#f8eacd"; ink = "#885319"; }
                default -> { mark = AegisDesign.Mark.DOC; tint = "#e8edf4"; ink = "#526681"; }
            }
            thumbBox.setStyle("-fx-background-color: " + tint + "; -fx-background-radius: 6;");
            Node thumbIcon = AegisDesign.vector(mark);
            if (thumbIcon instanceof Pane pane && !pane.getChildren().isEmpty() && pane.getChildren().get(0) instanceof javafx.scene.shape.SVGPath path) {
                path.setStyle("-fx-stroke: " + ink + "; -fx-stroke-width: 1.4;");
            }
            thumbIcon.setScaleX(1.55);
            thumbIcon.setScaleY(1.55);
            thumbBox.getChildren().add(thumbIcon);

            Label name = new Label(cf.getId() + cf.getExtension());
            name.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #17263a;");

            Label size = new Label(cf.getFormattedSize());
            size.setStyle("-fx-font-size: 11px; -fx-text-fill: #53647b;");

            card.getChildren().addAll(checkLine, thumbBox, name, size);
            card.setOnMouseClicked(e -> updateResultsPreview(cf));
            galleryFlowPane.getChildren().add(card);
        }

        updateSelectionStats();
    }

    private void updateSelectionStats() {
        int selectedCount = 0;
        long selectedBytes = 0;
        // Recovery includes checked files outside the current search or category.
        for (CarvedFileItem item : carvedFileList) {
            if (item.isSelected()) {
                selectedCount++;
                selectedBytes += item.getFile().getLengthBytes();
            }
        }

        String countLabel = selectedCount + (selectedCount == 1 ? " file" : " files");
        bottomSelectionStatsLabel.setText(countLabel + " selected   |   " + FormatUtil.formatBytes(selectedBytes));
        resultsRecoverButton.setText(selectedCount == 0 ? "Recover files" : "Recover " + countLabel);
        resultsRecoverButton.setDisable(selectedCount == 0);
    }

    private void updateResultsPreview(CarvedFile cf) {
        resultPreviewTitle.setText(cf.getId() + cf.getExtension());
        resultPreviewSubtitle.setText(cf.getFileType() + " • " + cf.getFormattedSize());
        resultPreviewFormat.setText(cf.getFileType() + " (" + cf.getExtension() + ")");
        resultPreviewLba.setText("LBA " + cf.getStartLba());
        resultPreviewScore.setText(String.format("%.1f%%", cf.getConfidenceScore() * 100));
        resultPreviewEntropy.setText(cf.isIntact() ? "Intact" : "May be incomplete");

        String hash = cf.getSha256Hash();
        resultPreviewHash.setText(hash != null ? hash.substring(0, Math.min(12, hash.length())) + "..." : "N/A");

        btnCopyHash.setDisable(hash == null);
        btnCopyHash.setOnAction(e -> {
            if (hash != null) {
                Clipboard clipboard = Clipboard.getSystemClipboard();
                ClipboardContent content = new ClipboardContent();
                content.putString(hash);
                clipboard.setContent(content);
                btnCopyHash.setText("✓ Copied!");
                javafx.animation.PauseTransition resetTimer = new javafx.animation.PauseTransition(Duration.millis(1500));
                resetTimer.setOnFinished(ev -> btnCopyHash.setText("📋 Copy Full Hash"));
                resetTimer.play();
            }
        });

        // Live image rendering if JPEG or PNG
        if (cf.getOutputFilePath() != null && new File(cf.getOutputFilePath()).exists() &&
                (cf.getExtension().equalsIgnoreCase(".jpg") || cf.getExtension().equalsIgnoreCase(".png"))) {
            try {
                Image img = new Image(new File(cf.getOutputFilePath()).toURI().toString(), 260, 140, true, true);
                resultPreviewImageView.setImage(img);
            } catch (Exception ignored) {
                resultPreviewImageView.setImage(null);
            }
        } else {
            resultPreviewImageView.setImage(null);
        }

        btnOpenRecoveredFile.setDisable(cf.getOutputFilePath() == null || !new File(cf.getOutputFilePath()).isFile());
        btnOpenRecoveredFile.setOnAction(e -> {
            if (cf.getOutputFilePath() != null) {
                try {
                    Desktop.getDesktop().open(new File(cf.getOutputFilePath()));
                } catch (Exception ex) {
                    activity("FAILED", "Open recovered file", "Windows could not open the file.");
                }
            }
        });
    }

    // =========================================================================
    // 4. DEDICATED DRIVE SANITIZER VIEW
    // =========================================================================
    private void setupSanitizerDedicatedView() {
        sanitizerDedicatedPane = new VBox(20);
        sanitizerDedicatedPane.setPadding(new Insets(30, 40, 30, 40));
        sanitizerDedicatedPane.setStyle("-fx-background-color: #ffffff;");

        Label title = new Label("Disk image eraser");
        title.setStyle("-fx-font-size: 22px; -fx-font-weight: 800; -fx-text-fill: #111827;");

        Label subtitle = new Label("Only disposable .img and .raw files can be erased here. Physical and USB drives cannot be wiped.");
        subtitle.setStyle("-fx-font-size: 13px; -fx-text-fill: #6b7280;");

        GridPane form = new GridPane();
        form.setHgap(16);
        form.setVgap(16);
        ColumnConstraints labelCol = new ColumnConstraints();
        labelCol.setMinWidth(150);
        ColumnConstraints inputCol = new ColumnConstraints();
        inputCol.setHgrow(Priority.ALWAYS);
        inputCol.setMaxWidth(640);
        form.getColumnConstraints().addAll(labelCol, inputCol);

        Label lbl1 = new Label("Target Storage Device:");
        lbl1.setStyle("-fx-font-weight: bold; -fx-text-fill: #374151;");
        comboSanitizerTarget = new ComboBox<>(sanitizableDeviceList);
        comboSanitizerTarget.setPrefWidth(540);
        comboSanitizerTarget.setMaxWidth(Double.MAX_VALUE);
        comboSanitizerTarget.setStyle("-fx-background-color: #ffffff; -fx-border-color: #d1d5db; -fx-border-radius: 6; -fx-background-radius: 6;");

        Callback<ListView<StorageDevice>, ListCell<StorageDevice>> deviceCellFactory = lv -> new ListCell<>() {
            @Override
            protected void updateItem(StorageDevice dev, boolean empty) {
                super.updateItem(dev, empty);
                if (empty || dev == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    HBox box = new HBox(8);
                    box.setAlignment(Pos.CENTER_LEFT);
                    box.setPadding(new Insets(4, 6, 4, 6));

                    Node icon;
                    if (dev.isSystemDrive()) {
                        icon = AegisUiComponents.createSystemLockBadge(15);
                    } else if (dev.isPhysical()) {
                        icon = AegisUiComponents.createVectorHardwareDiskRowIcon();
                    } else {
                        icon = AegisUiComponents.createVectorFolderIcon(15);
                    }

                    VBox nameCol = new VBox(2);
                    HBox topNameRow = new HBox(6);
                    topNameRow.setAlignment(Pos.CENTER_LEFT);

                    if (!dev.isPhysical()) {
                        Label branch = new Label("\u2514\u2500");
                        branch.setStyle("-fx-text-fill: #94a3b8; -fx-font-family: 'Consolas', monospace; -fx-font-size: 11px;");
                        box.getChildren().add(branch);
                    }

                    Label lblName = new Label(dev.getModel() != null ? dev.getModel() : dev.getDevicePath());
                    lblName.setStyle(dev.isPhysical()
                            ? "-fx-font-weight: 700; -fx-text-fill: #0f172a; -fx-font-size: 12.5px;"
                            : "-fx-font-weight: 600; -fx-text-fill: #1e293b; -fx-font-size: 12px;");

                    topNameRow.getChildren().add(lblName);

                    if (dev.isSystemDrive()) {
                        Label lblLock = new Label("OS PROTECTED");
                        lblLock.setStyle("-fx-background-color: #fee2e2; -fx-text-fill: #b91c1c; -fx-font-size: 9px; -fx-font-weight: 800; -fx-padding: 1 5; -fx-background-radius: 4;");
                        topNameRow.getChildren().add(lblLock);
                    }

                    Label lblPath = new Label(dev.getDevicePath());
                    lblPath.setStyle("-fx-font-size: 10.5px; -fx-text-fill: #64748b; -fx-font-family: 'Consolas', monospace;");

                    nameCol.getChildren().addAll(topNameRow, lblPath);

                    Region spacer = new Region();
                    HBox.setHgrow(spacer, Priority.ALWAYS);

                    Label badge = new Label(dev.getFormattedSize() + " \u2022 " + dev.getInterfaceType());
                    badge.setStyle("-fx-background-color: #f1f5f9; -fx-text-fill: #475569; -fx-font-size: 11px; -fx-font-weight: 600; -fx-padding: 2 7; -fx-background-radius: 6;");

                    box.getChildren().addAll(icon, nameCol, spacer, badge);
                    setGraphic(box);
                    setText(null);
                }
            }
        };

        comboSanitizerTarget.setCellFactory(deviceCellFactory);
        comboSanitizerTarget.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(StorageDevice dev, boolean empty) {
                super.updateItem(dev, empty);
                if (empty || dev == null) {
                    setText("Select an attached disk image…");
                    setGraphic(null);
                } else {
                    HBox box = new HBox(8);
                    box.setAlignment(Pos.CENTER_LEFT);

                    Node icon = dev.isSystemDrive()
                            ? AegisUiComponents.createSystemLockBadge(15)
                            : (dev.isPhysical() ? AegisUiComponents.createVectorHardwareDiskRowIcon() : AegisUiComponents.createVectorFolderIcon(15));

                    Label lblName = new Label(dev.getModel() != null ? dev.getModel() : dev.getDevicePath());
                    lblName.setStyle("-fx-font-weight: bold; -fx-text-fill: #111827; -fx-font-size: 12.5px;");

                    Label lblPath = new Label("(" + dev.getDevicePath() + ")");
                    lblPath.setStyle("-fx-font-size: 11px; -fx-text-fill: #6b7280;");

                    Region spacer = new Region();
                    HBox.setHgrow(spacer, Priority.ALWAYS);

                    if (dev.isSystemDrive()) {
                        Label lblLock = new Label("OS PROTECTED");
                        lblLock.setStyle("-fx-background-color: #fee2e2; -fx-text-fill: #b91c1c; -fx-font-size: 9px; -fx-font-weight: 800; -fx-padding: 1 5; -fx-background-radius: 4;");
                        box.getChildren().add(lblLock);
                    }

                    Label badge = new Label(dev.getFormattedSize() + " \u2022 " + dev.getInterfaceType());
                    badge.setStyle("-fx-background-color: #f1f5f9; -fx-text-fill: #475569; -fx-font-size: 11px; -fx-font-weight: 600; -fx-padding: 2 7; -fx-background-radius: 6;");

                    box.getChildren().addAll(icon, lblName, lblPath, spacer, badge);
                    setGraphic(box);
                    setText(null);
                }
            }
        });

        Label lbl2 = new Label("Sanitization Standard:");
        lbl2.setStyle("-fx-font-weight: bold; -fx-text-fill: #374151;");
        comboSanitizerStandard = new ComboBox<>();
        comboSanitizerStandard.getItems().addAll(SanitizationStandard.values());
        comboSanitizerStandard.setValue(SanitizationStandard.NIST_800_88_CLEAR);
        comboSanitizerStandard.setPrefWidth(540);
        comboSanitizerStandard.setMaxWidth(Double.MAX_VALUE);
        comboSanitizerStandard.setStyle("-fx-background-color: #ffffff; -fx-border-color: #d1d5db; -fx-border-radius: 6; -fx-background-radius: 6;");

        form.add(lbl1, 0, 0);
        form.add(comboSanitizerTarget, 1, 0);
        form.add(lbl2, 0, 1);
        form.add(comboSanitizerStandard, 1, 1);

        VBox standardInfoCard = new VBox(8);
        standardInfoCard.setPadding(new Insets(16));
        standardInfoCard.setStyle("-fx-background-color: #f8fafc; -fx-border-color: #e2e8f0; -fx-border-radius: 8;");

        lblSanitizerDescription = new Label("NIST SP 800-88 Rev 1 (Clear): Single pass zero-fill overwrite across all logical block addresses. Verifies residual entropy is 0.0000 bits/byte.");
        lblSanitizerDescription.setStyle("-fx-font-size: 12px; -fx-text-fill: #475569; -fx-wrap-text: true;");

        lblSanitizerPasses = new Label("Overwrite passes: 1 Pass");
        lblSanitizerPasses.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #0284c7;");

        standardInfoCard.getChildren().addAll(lblSanitizerDescription, lblSanitizerPasses);

        comboSanitizerStandard.setOnAction(e -> {
            SanitizationStandard std = comboSanitizerStandard.getValue();
            if (std != null) {
                lblSanitizerPasses.setText("Overwrite passes: " + std.getTotalPasses() + " Pass(es)");
                if (std == SanitizationStandard.DOD_5220_22_M) {
                    lblSanitizerDescription.setText("DoD 5220.22-M: 3-pass military specification. Pass 1: 0x00, Pass 2: 0xFF, Pass 3: Cryptographic pseudo-random data.");
                } else if (std == SanitizationStandard.GUTMANN_LITE) {
                    lblSanitizerDescription.setText("Gutmann Lite: 7-pass multi-pattern overwrite destroying magnetic domain and flash memory residual charges.");
                } else {
                    lblSanitizerDescription.setText("NIST SP 800-88: Industry standard media sanitization clear. This is an overwrite profile, not a media certification.");
                }
            }
        });

        Button btnExecuteDedicatedSanitize = new Button("Erase selected disk image…");
        btnExecuteDedicatedSanitize.setStyle("-fx-background-color: #dc2626; -fx-text-fill: white; -fx-font-size: 14px; -fx-font-weight: bold; -fx-padding: 10 24; -fx-background-radius: 6; -fx-cursor: hand;");

        btnExecuteDedicatedSanitize.disableProperty().bind(comboSanitizerTarget.valueProperty().isNull());
        btnExecuteDedicatedSanitize.setOnAction(e -> {
            StorageDevice dev = comboSanitizerTarget.getValue();
            if (dev != null) {
                promptAndSanitizeDrive(dev);
            } else {
                showAlert("Select Target", "Attach a disposable .img or .raw file first.");
            }
        });

        AegisDesign.heading(title);
        AegisDesign.supporting(subtitle);
        sanitizerDedicatedPane.getChildren().addAll(title, subtitle, form, standardInfoCard, btnExecuteDedicatedSanitize);
        sanitizerScrollPane = new ScrollPane(sanitizerDedicatedPane);
        sanitizerScrollPane.setFitToWidth(true);
        sanitizerScrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        sanitizerScrollPane.setStyle("-fx-background-color: #ffffff; -fx-background: #ffffff; -fx-border-color: transparent;");
    }

    // =========================================================================
    // 5. DEDICATED FILE & SLACK SHREDDER VIEW
    // =========================================================================
    private void setupFileEraserDedicatedView() {
        fileEraserDedicatedPane = new VBox(17);
        fileEraserDedicatedPane.setPadding(new Insets(22, 27, 22, 27));
        fileEraserDedicatedPane.setStyle("-fx-background-color: white; -fx-font-family: 'Segoe UI';");
        fileEraserScrollPane = new ScrollPane(fileEraserDedicatedPane);
        fileEraserScrollPane.setFitToWidth(true);
        fileEraserScrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        fileEraserScrollPane.getStyleClass().add("aegis-page-scroll");
        renderFileEraseStep(null, null);
    }

    private void renderFileEraseStep(java.nio.file.Path target,
                                     java.nio.file.attribute.BasicFileAttributes inspected) {
        boolean reviewing = target != null;
        Label title = new Label("File Eraser");
        AegisDesign.heading(title);
        FlowPane steps = new FlowPane(10, 6, fileEraseStep("1", "Choose file", !reviewing),
                ledgerLabel("\u203a", 17, "#50657c", false), fileEraseStep("2", "Confirm erase", reviewing));
        steps.setAlignment(Pos.CENTER_LEFT);
        fileEraserDedicatedPane.getChildren().setAll(title, steps, new Separator());

        if (!reviewing) {
            Button browse = scanAction("Browse files\u2026", AegisDesign.Mark.FOLDER, true);
            browse.setOnAction(e -> {
                FileChooser chooser = new FileChooser();
                chooser.setTitle("Choose one file to review");
                File file = chooser.showOpenDialog(primaryStage);
                if (file != null) reviewFileEraseTarget(file.toPath());
            });
            VBox choose = new VBox(8,
                    ledgerLabel("Which file do you want to erase?", 19, "#17283d", true),
                    ledgerLabel("Choose a single file. Folders and entire drives aren't accepted.", 13, "#50657c", false),
                    browse);
            choose.setPadding(new Insets(20, 0, 20, 0));
            fileEraserDedicatedPane.getChildren().addAll(choose, new Separator(),
                    ledgerLabel("Nothing has been erased.", 12, "#50657c", true));
            return;
        }

        String name = target.getFileName().toString();
        Label path = ledgerLabel(target.toString(), 13, "#50657c", false);
        path.setTooltip(new Tooltip(target.toString()));
        VBox file = new VBox(4, ledgerLabel(name, 18, "#17283d", true), path,
                ledgerLabel(FormatUtil.formatBytes(inspected.size()) + "  \u00b7  One file", 12, "#50657c", false));
        ComboBox<SanitizationStandard> method = new ComboBox<>();
        method.getItems().setAll(SanitizationStandard.values());
        method.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(SanitizationStandard value) {
                if (value == null) return "";
                return switch (value) {
                    case NIST_800_88_CLEAR -> "1-pass zero overwrite";
                    case NIST_800_88_PURGE -> "3-pass pattern and random overwrite";
                    case DOD_5220_22_M -> "3-pass overwrite";
                    case GUTMANN_LITE -> "7-pass overwrite";
                    case ZERO_FILL -> "Single-pass zero fill";
                    case RANDOM_FILL -> "Single-pass random fill";
                };
            }
            @Override public SanitizationStandard fromString(String input) {
                return method.getValue(); // This selector isn't editable.
            }
        });
        method.setValue(SanitizationStandard.DOD_5220_22_M);
        method.setPrefWidth(222);
        method.setAccessibleText("Overwrite method");
        FlowPane setting = new FlowPane(10, 6, ledgerLabel("Overwrite method", 13, "#17283d", true), method);
        setting.setAlignment(Pos.CENTER_LEFT);
        VBox question = new VBox(12, ledgerLabel("Confirm the file below", 19, "#17283d", true), file,
                new Separator(), setting,
                ledgerLabel("Permanent. The selected file will be overwritten and deleted.", 13, "#9e3b35", true),
                ledgerLabel("Backups and snapshots stay unchanged. Aegis can't verify full erasure on SSDs or USB flash drives.",
                        12, "#50657c", false));
        question.setMaxWidth(760);

        Button back = scanAction("Back", AegisDesign.Mark.BACK, false);
        back.setDefaultButton(true);
        back.setOnAction(e -> renderFileEraseStep(null, null));
        Button erase = scanAction("Erase " + name, AegisDesign.Mark.ERASE, false);
        erase.setId("confirm-file-erase");
        erase.setDefaultButton(false);
        erase.setMaxWidth(250);
        erase.setTextOverrun(OverrunStyle.ELLIPSIS);
        erase.setTooltip(new Tooltip("Erase " + target));
        erase.getStyleClass().remove("aegis-quiet");
        erase.getStyleClass().add("aegis-danger");
        erase.setStyle("-fx-background-color: #fff0ef; -fx-border-color: #eec6c3; -fx-text-fill: #9e3b35;");
        erase.setOnAction(e -> executeReviewedFileErase(target, inspected, method.getValue()));
        FlowPane buttons = new FlowPane(8, 5, back, erase);
        buttons.setAlignment(Pos.CENTER_RIGHT);
        Label status = ledgerLabel("Nothing has been erased yet.", 12, "#50657c", true);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox footer = new HBox(12, status, spacer, buttons);
        footer.setAlignment(Pos.CENTER_LEFT);
        fileEraserDedicatedPane.getChildren().addAll(question, new Separator(), footer);
        Platform.runLater(back::requestFocus);
    }

    private static HBox fileEraseStep(String number, String name, boolean active) {
        Label badge = ledgerLabel(number, 12, active ? "#ffffff" : "#50657c", true);
        badge.setAlignment(Pos.CENTER);
        badge.setMinSize(24, 24);
        badge.setStyle(badge.getStyle() + "-fx-background-color: " + (active ? "#165cb4" : "#eaf0f6")
                + "; -fx-background-radius: 12;");
        HBox step = new HBox(7, badge, ledgerLabel(name, 13, active ? "#17283d" : "#50657c", active));
        step.setAlignment(Pos.CENTER_LEFT);
        return step;
    }

    private void reviewFileEraseTarget(java.nio.file.Path chosen) {
        try {
            if (java.nio.file.Files.isSymbolicLink(chosen)) {
                showAlert("Choose a regular file", "Aegis does not erase symbolic links.");
                return;
            }
            java.nio.file.Path target = chosen.toRealPath();
            var inspected = fileEraseAttributes(target);
            if (!inspected.isRegularFile()) {
                showAlert("Choose a regular file", "Folders and entire drives aren't accepted.");
                return;
            }
            renderFileEraseStep(target, inspected);
        } catch (java.io.IOException | SecurityException ex) {
            showAlert("File unavailable", "Aegis couldn't read the selected file. Choose it again.");
        }
    }

    private static java.nio.file.attribute.BasicFileAttributes fileEraseAttributes(java.nio.file.Path target)
            throws java.io.IOException {
        return java.nio.file.Files.readAttributes(target, java.nio.file.attribute.BasicFileAttributes.class,
                java.nio.file.LinkOption.NOFOLLOW_LINKS);
    }

    private static boolean stillMatchesFileEraseTarget(java.nio.file.Path target,
            java.nio.file.attribute.BasicFileAttributes inspected) {
        try {
            var current = fileEraseAttributes(target);
            return current.isRegularFile() && target.equals(target.toRealPath())
                    && Objects.equals(current.fileKey(), inspected.fileKey())
                    && current.size() == inspected.size()
                    && current.creationTime().equals(inspected.creationTime())
                    && current.lastModifiedTime().equals(inspected.lastModifiedTime());
        } catch (java.io.IOException | SecurityException ex) {
            return false;
        }
    }

    private void executeReviewedFileErase(java.nio.file.Path target,
            java.nio.file.attribute.BasicFileAttributes inspected, SanitizationStandard method) {
        String trace = diagnosticOperation("FILE");
        if (method == null || !stillMatchesFileEraseTarget(target, inspected)) {
            renderFileEraseStep(null, null);
            diagnostic(trace, "BLOCKED", "FILE_ERASE.BLOCKED", "The selected file changed or is unavailable.");
            showAlert("File changed or is unavailable", "Nothing was erased. Choose the file again to review the current target.");
            return;
        }

        File file = target.toFile();
        diagnostic(trace, "STARTED", "FILE_ERASE.START", "Overwriting the selected file.");
        if (!FileEraser.wipeFile(file, method)) {
            diagnostic(trace, "FAILED", "FILE_ERASE.FAILED", "Overwrite or deletion could not be confirmed.");
            renderFileEraseStep(null, null);
            showAlert("File erase did not complete",
                    "The file may already have been overwritten. Check its location before trying again.");
            return;
        }

        AuditBlockchain.Block block = recordAuditSafely(trace,
                "FILE_SLACK_SHREDDING", file.getName(), method.getDisplayName(),
                "FILE_ERASE_" + System.currentTimeMillis(),
                "Selected file overwritten and deleted. Slack space coverage not verified.");
        renderFileEraseStep(null, null);
        diagnostic(trace, "COMPLETE", "FILE_ERASE.COMPLETE", "Selected file overwritten and deleted.");
        showSuccessScreen("File erase complete", file.getName() + " was overwritten and deleted",
                file.getParent(), "Overwrite passes: " + method.getTotalPasses(), null, block);
        if (block == null) showAuditWarning("File erased. Audit not saved.");
    }

    // =========================================================================
    // 6. SUCCESS SCREEN (STEP 4: SUCCESS & AUDIT COMPLETION)
    // =========================================================================
    private void setupSuccessView() {
        successViewPane = new VBox(22);
        successViewPane.setAlignment(Pos.CENTER);
        successViewPane.setPadding(new Insets(36));
        successViewPane.setStyle("-fx-font-family: 'Segoe UI'; -fx-background-color: #ffffff;");

        Node badge = AegisUiComponents.createSuccessFolderBadge(76);

        VBox textBox = new VBox(8);
        textBox.setAlignment(Pos.CENTER);

        HBox statusLine = new HBox(8);
        statusLine.setAlignment(Pos.CENTER);
        Label dot = new Label("●");
        dot.setStyle("-fx-text-fill: #16a34a; -fx-font-size: 14px;");

        successTitle = new Label("Data recovery complete");
        successTitle.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-text-fill: #16a34a;");
        statusLine.getChildren().addAll(dot, successTitle);

        successSummary = new Label();
        successSummary.setStyle("-fx-font-size: 24px; -fx-font-weight: 900; -fx-text-fill: #111827;");
        successSummary.setWrapText(true);
        successSummary.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);

        successSourceDrive = new Label("From: --");
        successSourceDrive.setStyle("-fx-font-size: 13px; -fx-text-fill: #4b5563;");
        successSourceDrive.setWrapText(true);

        successDestinationPath = new Label("Saved to: --");
        successDestinationPath.setStyle("-fx-font-size: 13px; -fx-text-fill: #4b5563;");
        successDestinationPath.setWrapText(true);
        successDestinationPath.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);

        successBlockchainBadge = new Label();
        successBlockchainBadge.setStyle("-fx-background-color: #f0fdf4; -fx-text-fill: #15803d; -fx-font-size: 11px; -fx-font-weight: bold; -fx-padding: 4 12; -fx-background-radius: 12; -fx-border-color: #bbf7d0; -fx-border-radius: 12;");
        successBlockchainBadge.setWrapText(true);

        textBox.getChildren().addAll(statusLine, successSummary, successSourceDrive, successDestinationPath, successBlockchainBadge);

        FlowPane buttonBar = new FlowPane(12, 10);
        buttonBar.setAlignment(Pos.CENTER);

        btnSuccessExplorer = scanAction("Open recovered folder", AegisDesign.Mark.FOLDER, true);
        btnSuccessExplorer.managedProperty().bind(btnSuccessExplorer.visibleProperty());

        Button btnOpenPDF = scanAction("View audit PDF", AegisDesign.Mark.DOC, false);
        btnSuccessAuditPdf = btnOpenPDF;
        btnOpenPDF.managedProperty().bind(btnOpenPDF.visibleProperty());
        btnOpenPDF.setOnAction(e -> {
            if (lastGeneratedCert != null && lastGeneratedCert.exists()) {
                try {
                    Desktop.getDesktop().open(lastGeneratedCert);
                } catch (Exception ex) {
                    activity("FAILED", "Open audit PDF", "Windows could not open the PDF.");
                }
            } else {
                showCertificatesView();
            }
        });

        Button btnViewBlockchain = scanAction("View audit ledger", AegisDesign.Mark.LINK, false);
        btnViewBlockchain.setOnAction(e -> showBlockchainLedgerView());

        Button btnHome = scanAction("Return to storage devices", AegisDesign.Mark.HOME, false);
        btnHome.setOnAction(e -> showDrivesView());

        buttonBar.getChildren().addAll(btnSuccessExplorer, btnOpenPDF, btnViewBlockchain, btnHome);
        successViewPane.getChildren().addAll(badge, textBox, buttonBar);
    }

    private ScrollPane successScrollPane;
    private Button btnSuccessExplorer;

    private void openRecoveredFolder(File savedFolder) {
        if (!savedFolder.isDirectory()) {
            showAlert("Recovered folder unavailable",
                    "Aegis couldn't find this folder:\n" + savedFolder.getAbsolutePath()
                            + "\nReconnect the destination drive if it was removed.");
            return;
        }
        try {
            Desktop.getDesktop().open(savedFolder);
        } catch (Exception ex) {
            activity("FAILED", "Open recovered folder", "Windows could not open the folder.");
            showAlert("Couldn't open recovered folder", "Open this folder in Explorer:\n" + savedFolder.getAbsolutePath());
        }
    }

    private void showRecoveryComplete(int count, String size, String source, File savedFolder,
                                      File cert, AuditBlockchain.Block block) {
        String files = count == 1 ? " file recovered" : " files recovered";
        File folder = savedFolder.getAbsoluteFile();
        showSuccessScreen("Data recovery complete", count + files + " \u00b7 " + size, source,
                folder.getPath(), cert, block, folder);
    }

    private void showSuccessScreen(String title, String summary, String source, String path, File cert, AuditBlockchain.Block block) {
        showSuccessScreen(title, summary, source, path, cert, block, null);
    }

    private void showSuccessScreen(String title, String summary, String source, String path, File cert,
                                   AuditBlockchain.Block block, File savedFolder) {
        this.lastGeneratedCert = cert;
        if (btnSuccessAuditPdf != null) btnSuccessAuditPdf.setVisible(cert != null);
        btnSuccessExplorer.setVisible(savedFolder != null);
        btnSuccessExplorer.setOnAction(savedFolder == null ? null : e -> openRecoveredFolder(savedFolder));
        successTitle.setText(title);
        successSummary.setText(summary);
        successSourceDrive.setText("From: " + source);
        successDestinationPath.setText((savedFolder == null ? "Details: " : "Saved to: ") + path);
        successBlockchainBadge.setVisible(block != null);
        successBlockchainBadge.setManaged(block != null);
        successBlockchainBadge.setStyle("-fx-background-color: #f0fdf4; -fx-text-fill: #15803d; -fx-font-size: 11px; -fx-font-weight: bold; -fx-padding: 4 12; -fx-background-radius: 12;");
        if (block != null) {
            successBlockchainBadge.setText("Recorded in local audit log \u00b7 Block #" + block.getIndex());
        }
        setStep(4, "Step 4: Results summary");

        contentArea.getChildren().clear();
        if (successScrollPane == null) {
            successScrollPane = new ScrollPane(successViewPane);
            successScrollPane.setFitToWidth(true);
            successScrollPane.setFitToHeight(true);
            successScrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
            successScrollPane.getStyleClass().add("aegis-page-scroll");
        }
        contentArea.getChildren().add(successScrollPane);
    }

    // =========================================================================
    // 7. BLOCKCHAIN AUDIT LEDGER VIEW (NTRO SIH26149 THEME HIGHLIGHT)
    // =========================================================================
    private AuditBlockchain.Block recordAuditSafely(String trace, String action, String target, String method,
                                                     String evidence, String details) {
        return recordAuditSafely(trace, action, target, method, evidence, details, Map.of());
    }

    private AuditBlockchain.Block recordAuditSafely(String trace, String action, String target, String method,
                                                     String evidence, String details, Map<String, String> outcomeFacts) {
        try {
            AuditBlockchain.Block entry = AuditBlockchain.getInstance().recordAuditBlock(action, target, method, evidence, details);
            diagnostic(trace, "COMPLETE", "AUDIT.SAVED", "Local audit entry saved.", Map.of("Ledger entry", Integer.toString(entry.getIndex())));
            return entry;
        } catch (AuditBlockchain.AuditPersistenceException unavailable) {
            Map<String, String> facts = new java.util.LinkedHashMap<>();
            facts.put("Audit entry", "Not saved");
            facts.putAll(outcomeFacts);
            facts.put("Next check", "Local reports folder");
            diagnostic(trace, "FAILED", "AUDIT.WRITE_FAILED", "Could not save local audit entry.", facts);
            return null;
        }
    }

    private void showAuditWarning(String message) {
        successBlockchainBadge.setText(message);
        successBlockchainBadge.setStyle("-fx-background-color: #fff7e7; -fx-text-fill: #803c08; -fx-font-size: 11px; -fx-font-weight: bold; -fx-padding: 4 12; -fx-background-radius: 12;");
        successBlockchainBadge.setManaged(true);
        successBlockchainBadge.setVisible(true);
    }

    private void showBlockchainLedgerView() {
        if (sidebarContainer != null && navSidebar != null) {
            sidebarContainer.getChildren().setAll(navSidebar);
        }
        setActiveNav(btnNavBlockchain);
        breadcrumbLabel.setText("Audit > Local ledger");

        VBox ledgerBox = new VBox(16);
        ledgerBox.setPadding(new Insets(24, 28, 24, 28));
        ledgerBox.setStyle("-fx-background-color: #ffffff; -fx-font-family: 'Segoe UI';");

        VBox titleBox = new VBox(2);
        Label title = new Label("Local audit ledger");
        Label subtitle = new Label("Activity recorded on this copy of Aegis.");
        AegisDesign.heading(title);
        AegisDesign.supporting(subtitle);
        titleBox.getChildren().addAll(title, subtitle);

        final AuditBlockchain ledger;
        try {
            ledger = AuditBlockchain.getInstance();
        } catch (AuditBlockchain.AuditPersistenceException unavailable) {
            activity("FAILED", "Local audit", "Could not open the ledger. The existing file was kept.");
            Label message = ledgerLabel("The local ledger could not be opened. Its existing file was kept.", 14, "#993823", false);
            message.setWrapText(true);
            Button retry = scanAction("Try again", AegisDesign.Mark.REFRESH, false);
            retry.setOnAction(e -> showBlockchainLedgerView());
            ledgerBox.getChildren().addAll(titleBox, message, retry);
            contentArea.getChildren().setAll(ledgerBox);
            return;
        }
        Label statusBadge = new Label();
        Runnable checkLedger = () -> {
            boolean valid = ledger.isChainValid();
            statusBadge.setText(valid ? "Local ledger check passed" : "Local ledger check failed");
            statusBadge.setStyle(String.format(
                    "-fx-background-color: %s; -fx-text-fill: %s; -fx-font-weight: bold; "
                            + "-fx-font-size: 11px; -fx-padding: 5 10; -fx-background-radius: 12;",
                    valid ? "#e4f6eb" : "#fae7e3", valid ? "#20654a" : "#993823"));
        };
        checkLedger.run();
        Button btnVerify = scanAction("Check ledger", AegisDesign.Mark.REFRESH, false);
        btnVerify.setOnAction(e -> checkLedger.run());
        FlowPane header = new FlowPane(12, 8, titleBox, statusBadge, btnVerify);
        header.setMinWidth(0);
        header.setAlignment(Pos.CENTER_LEFT);

        ScrollPane scroll = new ScrollPane();
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setStyle("-fx-background-color: transparent; -fx-background: #ffffff;");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        VBox blockList = new VBox(8);
        blockList.setPadding(new Insets(2, 8, 3, 0));
        List<AuditBlockchain.Block> blocks = ledger.getBlocks();
        for (int i = blocks.size() - 1; i >= 0; i--) {
            blockList.getChildren().add(createLedgerCard(blocks.get(i)));
        }
        if (blocks.isEmpty()) {
            blockList.getChildren().add(ledgerLabel("No local audit entries.", 13, "#526579", false));
        }

        scroll.setContent(blockList);
        ledgerBox.getChildren().addAll(header, scroll);
        contentArea.getChildren().setAll(ledgerBox);
    }

    private VBox createLedgerCard(AuditBlockchain.Block block) {
        String action = Objects.toString(block.getAction(), "");
        String heading = switch (action) {
            case "EVIDENCE_RECOVERY", "EVIDENCE_CARVING" -> "Files recovered";
            case "GENESIS_INITIALIZATION" -> "Ledger initialized";
            case "FILE_SLACK_SHREDDING", "FILE_SHREDDING" -> "File shredded";
            case "DATA_SANITIZATION" -> "Data sanitization";
            default -> action.isBlank() ? "Audit entry" : action;
        };
        Label badge = ledgerLabel("Block #" + block.getIndex(), 11, "#2154a0", true);
        badge.setStyle(badge.getStyle()
                + "-fx-background-color: #e7effe; -fx-background-radius: 7; -fx-padding: 3 7;");
        FlowPane headingRow = new FlowPane(8, 4, ledgerLabel(heading, 15, "#17263a", true), badge);
        headingRow.setMinWidth(0);
        headingRow.setAlignment(Pos.CENTER_LEFT);
        String target = Objects.toString(block.getTargetDevice(), "Unknown target");
        Label metadata = ledgerLabel(target + "  \u00b7  " + ledgerTimestamp(block.getTimestamp()), 12, "#526579", false);
        String summary = "GENESIS_INITIALIZATION".equals(action)
                ? "Local audit history created." : Objects.toString(block.getDetails(), "");
        Label description = ledgerLabel(summary, 13, "#25374c", false);
        description.setVisible(!summary.isBlank());
        description.managedProperty().bind(description.visibleProperty());
        VBox summaryBox = new VBox(3, headingRow, metadata, description);
        summaryBox.setMinWidth(0);
        HBox.setHgrow(summaryBox, Priority.ALWAYS);

        VBox details = new VBox(8, new Separator(),
                ledgerField("Method", block.getStandardOrMethod(), false),
                ledgerField("Evidence hash", block.getEvidenceHash(), true),
                ledgerField("Previous block hash", block.getPreviousHash(), true),
                ledgerField("Block hash", block.getHash(), true));
        details.setVisible(false);
        details.managedProperty().bind(details.visibleProperty());

        Button toggle = scanAction("Show details", AegisDesign.Mark.CHEVRON, false);
        toggle.setAccessibleText("Show details for block " + block.getIndex());
        toggle.setOnAction(e -> {
            details.setVisible(!details.isVisible());
            String text = details.isVisible() ? "Hide details" : "Show details";
            toggle.setText(text);
            toggle.setAccessibleText(text + " for block " + block.getIndex());
            toggle.getGraphic().setRotate(details.isVisible() ? 180 : 0);
        });
        HBox summaryRow = new HBox(10, summaryBox, toggle);
        summaryRow.setAlignment(Pos.CENTER_LEFT);

        VBox card = new VBox(7, summaryRow, details);
        card.setPadding(new Insets(9, 13, 9, 13));
        card.setStyle("-fx-background-color: #f8fafc; -fx-background-radius: 8; "
                + "-fx-border-color: #dbe3ed; -fx-border-radius: 8;");
        return card;
    }

    private static String ledgerTimestamp(String stamp) {
        if (stamp == null || stamp.isBlank()) return "Date unavailable";
        try {
            var source = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ENGLISH);
            var display = java.time.format.DateTimeFormatter.ofPattern("dd MMM yyyy, h:mm a", Locale.ENGLISH);
            return java.time.LocalDateTime.parse(stamp, source).format(display);
        } catch (java.time.DateTimeException ignored) {
            return stamp; // Keep legacy timestamps without inventing an offset or date.
        }
    }

    private static Label ledgerLabel(String value, int size, String color, boolean bold) {
        Label label = new Label(value);
        label.setWrapText(true);
        label.setMinWidth(0);
        label.setStyle("-fx-font-size: " + size + "px; -fx-text-fill: " + color
                + "; -fx-font-weight: " + (bold ? "bold" : "normal") + ";");
        return label;
    }

    private VBox ledgerField(String name, String value, boolean hash) {
        Label heading = ledgerLabel(name, 11, "#526579", true);
        boolean available = value != null && !value.isBlank();
        Label text = ledgerLabel(available ? value : "Unavailable", 12, "#17263a", false);
        if (!hash || !available) return new VBox(3, heading, text);

        text.setStyle(text.getStyle() + "-fx-font-family: Consolas;");
        Button copy = scanAction("Copy hash", AegisDesign.Mark.COPY, false);
        copy.setAccessibleText("Copy " + name.toLowerCase(Locale.ROOT));
        copy.setOnAction(e -> {
            ClipboardContent content = new ClipboardContent();
            content.putString(value);
            if (Clipboard.getSystemClipboard().setContent(content)) {
                copy.setText("Copied");
                var reset = new javafx.animation.PauseTransition(Duration.millis(1250));
                reset.setOnFinished(ev -> copy.setText("Copy hash"));
                reset.play();
            } else {
                showAlert("Couldn't copy hash", "The Windows clipboard is unavailable. Try again.");
            }
        });
        FlowPane row = new FlowPane(10, 4, text, copy);
        row.setMinWidth(0);
        row.setAlignment(Pos.CENTER_LEFT);
        return new VBox(3, heading, row);
    }


    // =========================================================================
    // BOTTOM BAR & LOG DRAWER
    // =========================================================================
    private Node createBottomBar() {
        VBox container = new VBox();

        HBox bar = new HBox(12);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(3, 14, 3, 14));
        bar.getStyleClass().add("aegis-footer");

        var dot = new javafx.scene.shape.Circle(3, javafx.scene.paint.Color.web("#508069"));
        dot.setMouseTransparent(true);

        bottomStatusLabel = new Label("Ready");
        bottomStatusLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #4f5966;");

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        btnToggleLog = new Button("Session Activity");
        btnToggleLog.getStyleClass().add("aegis-footer-button");
        btnToggleLog.setGraphic(AegisDesign.vector(AegisDesign.Mark.CHEVRON));
        btnToggleLog.setContentDisplay(ContentDisplay.RIGHT);
        btnToggleLog.setGraphicTextGap(4);
        btnToggleLog.setAccessibleText("Show session activity");
        btnToggleLog.setOnAction(e -> toggleLog());

        bar.getChildren().addAll(dot, bottomStatusLabel, sp, btnToggleLog);

        // Apple / iOS-Inspired Forensic Audit Console (smooth dark aesthetic)
        logDrawer = new VBox(0);
        logDrawer.getStyleClass().add("terminal-window");
        logDrawer.setStyle("-fx-background-color:white;");
        logDrawer.setPrefHeight(0);
        logDrawer.setMaxHeight(Region.USE_PREF_SIZE);
        logDrawer.setMinHeight(0);
        logDrawer.setOpacity(0.0);
        logDrawer.setVisible(false);
        logDrawer.setManaged(false);

        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(logDrawer.widthProperty());
        clip.heightProperty().bind(logDrawer.heightProperty());
        logDrawer.setClip(clip);

        diagnostics = new SessionActivityPane();
        VBox.setVgrow(diagnostics, Priority.ALWAYS);
        logDrawer.getChildren().add(diagnostics);
        container.getChildren().addAll(bar, logDrawer);
        return container;
    }

    private void toggleLog() {
        if (drawerAnimation != null) {
            drawerAnimation.stop();
        }

        logOpen = !logOpen;
        btnToggleLog.getGraphic().setRotate(logOpen ? 180 : 0);
        btnToggleLog.setAccessibleText(logOpen ? "Hide session activity" : "Show session activity");

        if (logOpen) {
            logDrawer.setVisible(true);
            logDrawer.setManaged(true);
            drawerAnimation = new Timeline(
                new KeyFrame(Duration.ZERO,
                    new KeyValue(logDrawer.prefHeightProperty(), logDrawer.getHeight(), Interpolator.EASE_BOTH),
                    new KeyValue(logDrawer.opacityProperty(), logDrawer.getOpacity(), Interpolator.EASE_BOTH)
                ),
                new KeyFrame(Duration.millis(220),
                    new KeyValue(logDrawer.prefHeightProperty(), DRAWER_TARGET_HEIGHT, Interpolator.EASE_BOTH),
                    new KeyValue(logDrawer.opacityProperty(), 1.0, Interpolator.EASE_BOTH)
                )
            );
            drawerAnimation.play();
        } else {
            drawerAnimation = new Timeline(
                new KeyFrame(Duration.ZERO,
                    new KeyValue(logDrawer.prefHeightProperty(), logDrawer.getHeight(), Interpolator.EASE_BOTH),
                    new KeyValue(logDrawer.opacityProperty(), logDrawer.getOpacity(), Interpolator.EASE_BOTH)
                ),
                new KeyFrame(Duration.millis(200),
                    new KeyValue(logDrawer.prefHeightProperty(), 0.0, Interpolator.EASE_BOTH),
                    new KeyValue(logDrawer.opacityProperty(), 0.0, Interpolator.EASE_BOTH)
                )
            );
            drawerAnimation.setOnFinished(e -> {
                logDrawer.setVisible(false);
                logDrawer.setManaged(false);
            });
            drawerAnimation.play();
        }
    }

    private String diagnosticOperation(String prefix) {
        return diagnostics == null ? "SESSION" : diagnostics.operation(prefix);
    }

    private void diagnostic(String operation, String outcome, String code, String detail) {
        diagnostic(operation, outcome, code, detail, Map.of());
    }

    private void diagnostic(String operation, String outcome, String code, String detail, Map<String, String> facts) {
        var event = new SessionDiagnostics.Event(java.time.Instant.now(), outcome,
                operation == null ? "SESSION" : operation, code, detail, facts);
        Runnable display = () -> { if (diagnostics != null) diagnostics.append(event); };
        if (Platform.isFxApplicationThread()) display.run(); else Platform.runLater(display);
    }

    private void activity(String outcome, String operation, String detail) {
        String area = operation.toUpperCase(Locale.ROOT).replace(' ', '_');
        diagnostic("SESSION", "COMPLETED".equals(outcome) ? "COMPLETE" : outcome, area + "." + outcome, detail);
    }

    private long pauseRequestVersion;
    private String scanPhaseBeforePause;
    private Task<?> activeScanTask;
    private boolean activeOperationErasesImage;

    private void goBackFromScan() {
        Task<?> running = activeScanTask;
        if (running != null && !running.isDone()) {
            ButtonType keep = new ButtonType("Keep going", ButtonBar.ButtonData.CANCEL_CLOSE);
            ButtonType stop = new ButtonType(activeOperationErasesImage ? "Stop overwrite" : "Stop scan",
                    ButtonBar.ButtonData.OTHER);
            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION, "", keep, stop);
            confirm.initOwner(primaryStage);
            confirm.setTitle(activeOperationErasesImage ? "Stop image overwrite?" : "Stop scan?");
            confirm.setHeaderText(activeOperationErasesImage ? "Stop overwriting this image?" : "Stop this scan?");
            confirm.setContentText(activeOperationErasesImage
                    ? "The disk image may already be partly overwritten."
                    : "This scan will stop. To scan again, start a new scan from Storage Devices.");
            if (confirm.showAndWait().orElse(keep) != stop) return;
            // If the operation finished while the dialog was open, leave its result on screen.
            if (running != activeScanTask || running.isDone()) return;
            cancelActiveOperation();
        }
        showDrivesView();
    }

    private void togglePauseResume() {
        synchronized (scanPauseLock) {
            if (activeScanTask == null || activeScanTask.isDone() || isScanCancelled) return;
            isScanPaused = !isScanPaused;
            pauseRequestVersion++;
            if (isScanPaused) {
                pauseStartedAtMs = 0L;
                btnPauseResumeScan.setText("Resume");
                btnPauseResumeScan.setGraphic(AegisDesign.vector(AegisDesign.Mark.PLAY));
                if (scanPhaseBadge != null) {
                    scanPhaseBeforePause = scanPhaseBadge.getText();
                    scanPhaseBadge.setText("Pausing...");
                    scanPhaseBadge.setStyle("-fx-background-color: #fef3c7; -fx-border-color: #f59e0b; -fx-border-radius: 10; -fx-background-radius: 10; -fx-padding: 2 8;  -fx-text-fill: #92400e;");
                }
                diagnostic(activeDiagnosticOperation, "INFO", "TASK.PAUSE_REQUESTED", "Waiting for the worker checkpoint.");
            } else {
                if (pauseStartedAtMs > 0) {
                    totalPausedMs += (System.currentTimeMillis() - pauseStartedAtMs);
                    pauseStartedAtMs = 0L;
                }
                btnPauseResumeScan.setText("Pause");
                btnPauseResumeScan.setGraphic(AegisDesign.vector(AegisDesign.Mark.PAUSE));
                if (scanPhaseBadge != null) {
                    scanPhaseBadge.setText(scanPhaseBeforePause == null ? "Working" : scanPhaseBeforePause);
                    scanPhaseBadge.setStyle("-fx-background-color: #eff6ff; -fx-border-color: #bfdbfe; -fx-border-radius: 10; -fx-background-radius: 10; -fx-padding: 2 8;  -fx-text-fill: #1d4ed8;");
                }
                if (waveformPane != null) waveformPane.startAnimation();
                diagnostic(activeDiagnosticOperation, "INFO", "TASK.RESUMED", "Worker resumed.");
                scanPauseLock.notifyAll();
            }
        }
    }

    private void cancelActiveOperation() {
        synchronized (scanPauseLock) {
            pauseRequestVersion++;
            isScanCancelled = true;
            isScanPaused = false;
            pauseStartedAtMs = 0L;
            scanPauseLock.notifyAll();
        }
        if (activeScanTask != null) activeScanTask.cancel(true);
        if (activeScanThread != null) {
            activeScanThread.interrupt();
        }
        if (waveformPane != null) {
            waveformPane.stopAnimation();
        }
    }

    /**
     * Blocks the calling background worker thread immediately while paused.
     * Uses wait/notifyAll so pause consumes 0% CPU and resume wakes instantly.
     *
     * @return true if the operation was cancelled and the worker should stop
     */
    private boolean waitIfPausedOrCancelled() {
        synchronized (scanPauseLock) {
            while (isScanPaused && !isScanCancelled) {
                if (pauseStartedAtMs == 0L) {
                    pauseStartedAtMs = System.currentTimeMillis();
                    long acknowledged = pauseRequestVersion;
                    Platform.runLater(() -> {
                        synchronized (scanPauseLock) {
                            if (isScanPaused && !isScanCancelled && pauseRequestVersion == acknowledged) {
                                if (scanPhaseBadge != null) scanPhaseBadge.setText("Paused");
                                if (waveformPane != null) waveformPane.stopAnimation();
                                diagnostic(activeDiagnosticOperation, "INFO", "TASK.PAUSED", "Worker reached the pause checkpoint.");
                            }
                        }
                    });
                }
                try {
                    scanPauseLock.wait();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return true;
                }
            }
            return isScanCancelled || Thread.currentThread().isInterrupted();
        }
    }

    @Override
    public void stop() {
        isWatcherActive = false;
        cancelActiveOperation();
    }

    // =========================================================================
    // NAVIGATION CONTROLLER
    // =========================================================================
    private void showDrivesView() {
        if (sidebarContainer != null && navSidebar != null) {
            sidebarContainer.getChildren().setAll(navSidebar);
        }
        setActiveNav(btnNavStorageDevices);
        setStep(1, "Step 1: Select Storage Device");
        contentArea.getChildren().clear();
        contentArea.getChildren().add(drivesViewPane);
    }

    private void showScanningView(String title, String subtitle, boolean isSanitizing) {
        if (sidebarContainer != null && scanSidebar != null) {
            sidebarContainer.getChildren().setAll(scanSidebar);
        }
        activeOperationErasesImage = isSanitizing;
        scanHeaderTitle.setText(title);
        scanHeaderSubtitle.setText(subtitle);
        scanPhaseBadge.setText(isSanitizing ? "Overwriting disk image" : "Looking for files");
        scanPhaseBadge.setStyle("-fx-background-color: #eff6ff; -fx-border-color: #bfdbfe; -fx-border-radius: 10; -fx-background-radius: 10; -fx-padding: 2 8;  -fx-text-fill: #1d4ed8;");
        if (btnPauseResumeScan != null) {
            btnPauseResumeScan.setText("Pause");
            btnPauseResumeScan.setGraphic(AegisDesign.vector(AegisDesign.Mark.PAUSE));
        }
        synchronized (scanPauseLock) {
            isScanPaused = false;
            pauseRequestVersion++;
            isScanCancelled = false;
            pauseStartedAtMs = 0L;
            totalPausedMs = 0L;
        }
        scanProgressBar.setProgress(0);
        if (waveformPane != null) {
            waveformPane.setWriteMode(isSanitizing);
            waveformPane.reset();
            waveformPane.startAnimation();
        }
        lblPicturesCount.setText("0 files");
        lblVideosCount.setText("0 files");
        lblAudioCount.setText("0 files");
        lblDocumentsCount.setText("0 files");
        lblArchivesCount.setText("0 files");
        lblOtherCount.setText("0 files");
        if (lblSideAllCount != null) {
            lblSideAllCount.setText("0");
            lblSidePicCount.setText("0");
            lblSideVidCount.setText("0");
            lblSideAudCount.setText("0");
            lblSideDocCount.setText("0");
            lblSideArcCount.setText("0");
            lblSideOthCount.setText("0");
        }
        lblRecentDiscovery.setText("0h 00m elapsed. Deep scanning volume storage sectors...");
        btnReviewFoundItems.setText("Review found items");

        setStep(2, isSanitizing ? "Step 2: Real-Time Entropy Purge & Sector Wiping" : "Step 2: Scan for files");

        contentArea.getChildren().clear();
        contentArea.getChildren().add(scanningScrollPane != null ? scanningScrollPane : scanningViewPane);
    }

    private void showResultsView() {
        if (sidebarContainer != null && scanSidebar != null) {
            sidebarContainer.getChildren().setAll(scanSidebar);
        }
        setStep(3, "Step 3: Review and recover");
        applyFilters();
        resultsHeaderTitle.setText("Recovery Results");
        int found = carvedFileList.size();
        String count = found + (found == 1 ? " file found" : " files found");
        resultsHeaderSubtitle.setText(resultsSourceDevice == null ? count : resultsSourceDevice.getModel() + "  |  " + count);
        contentArea.getChildren().clear();
        contentArea.getChildren().add(resultsViewPane);
    }

    private void showDriveReviewView() {
        if (sidebarContainer != null && navSidebar != null) {
            sidebarContainer.getChildren().setAll(navSidebar);
        }
        setActiveNav(btnNavSanitizer);
        breadcrumbLabel.setText("Sanitization > Drive review");
        DriveReviewPane view = new DriveReviewPane(this::showSanitizerDedicatedView,
                () -> com.aegis.nativeio.DriveReviewInventory.summarize(masterDeviceList));
        contentArea.getChildren().setAll(view);
        view.refresh();
    }

    private void showSanitizerDedicatedView() {
        if (sidebarContainer != null && navSidebar != null) {
            sidebarContainer.getChildren().setAll(navSidebar);
        }
        setActiveNav(btnNavSanitizer);
        breadcrumbLabel.setText("Data Sanitization > Erasure Wizard");
        if (isDiskImage(selectedDevice)) comboSanitizerTarget.setValue(selectedDevice);
        contentArea.getChildren().clear();
        contentArea.getChildren().add(sanitizerScrollPane != null ? sanitizerScrollPane : sanitizerDedicatedPane);
    }

    private void showFileEraserDedicatedView() {
        if (sidebarContainer != null && navSidebar != null) {
            sidebarContainer.getChildren().setAll(navSidebar);
        }
        setActiveNav(btnNavFileEraser);
        breadcrumbLabel.setText("Sanitization > File Eraser");
        contentArea.getChildren().clear();
        contentArea.getChildren().add(fileEraserScrollPane != null ? fileEraserScrollPane : fileEraserDedicatedPane);
    }

    @SuppressWarnings("unchecked")
    private void showCertificatesView() {
        if (sidebarContainer != null && navSidebar != null) {
            sidebarContainer.getChildren().setAll(navSidebar);
        }
        setActiveNav(btnNavCertificates);
        breadcrumbLabel.setText("Audit > Reports");
        refreshReports();

        VBox certBox = new VBox(16);
        certBox.setPadding(new Insets(24, 28, 24, 28));
        certBox.setStyle("-fx-background-color: #ffffff;");

        FlowPane bar = new FlowPane(12, 8);
        bar.setMinWidth(0);
        bar.setAlignment(Pos.CENTER_LEFT);

        VBox titleBox = new VBox(2);
        Label title = new Label("Audit reports");
        title.setStyle("-fx-font-size: 19px; -fx-font-weight: 800; -fx-text-fill: #111827;");
        title.setWrapText(true);
        Label sub = new Label("PDF reports created by this copy of Aegis.");
        sub.setStyle("-fx-font-size: 12px; -fx-text-fill: #6b7280;");
        sub.setWrapText(true);
        AegisDesign.heading(title);
        AegisDesign.supporting(sub);
        titleBox.getChildren().addAll(title, sub);

        Button btnRefresh = scanAction("Refresh", AegisDesign.Mark.REFRESH, false);
        Button btnOpenDir = scanAction("Open reports folder", AegisDesign.Mark.FOLDER, false);
        btnOpenDir.setOnAction(e -> {
            try {
                File dir = AegisPaths.reports().toFile();
                if (!dir.exists()) dir.mkdirs();
                Desktop.getDesktop().open(dir);
            } catch (Exception ex) {
                activity("FAILED", "Open reports folder", "Windows could not open the folder.");
                showAlert("Couldn't open reports folder", "The local reports folder couldn't be opened.");
            }
        });
        bar.getChildren().addAll(titleBox, btnRefresh, btnOpenDir);

        TableView<File> repTable = new TableView<>();
        repTable.setItems(reportList);
        repTable.setPlaceholder(new Label("No audit PDFs found."));
        repTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        VBox.setVgrow(repTable, Priority.ALWAYS);
        Runnable refreshTable = () -> {
            File remembered = repTable.getSelectionModel().getSelectedItem();
            repTable.getSelectionModel().clearSelection();
            refreshReports();
            if (remembered != null && reportList.contains(remembered)) {
                repTable.getSelectionModel().select(remembered);
            }
            repTable.sort();
        };
        btnRefresh.setOnAction(e -> refreshTable.run());

        TableColumn<File, File> colName = new TableColumn<>("Report");
        colName.setPrefWidth(380);
        colName.setCellValueFactory(f -> new javafx.beans.property.SimpleObjectProperty<>(f.getValue()));
        colName.setComparator(Comparator.comparing(AegisApp::auditReportTitle, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        colName.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(File file, boolean empty) {
                super.updateItem(file, empty);
                boolean hasFile = !empty && file != null;
                setText(hasFile ? auditReportTitle(file) : null);
                setTooltip(hasFile ? new Tooltip(file.getName()) : null);
                setAccessibleText(hasFile ? auditReportTitle(file) + ", " + file.getName() : null);
            }
        });

        TableColumn<File, Long> colSize = new TableColumn<>("Size");
        colSize.setMinWidth(75);
        colSize.setPrefWidth(100);
        colSize.setCellValueFactory(f -> new javafx.beans.property.SimpleObjectProperty<>(f.getValue().length()));
        colSize.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(Long bytes, boolean empty) {
                super.updateItem(bytes, empty);
                setText(empty || bytes == null ? null : FormatUtil.formatBytes(bytes));
            }
        });

        TableColumn<File, Long> colDate = new TableColumn<>("Modified");
        colDate.setMinWidth(150);
        colDate.setPrefWidth(200);
        colDate.setCellValueFactory(f -> new javafx.beans.property.SimpleObjectProperty<>(f.getValue().lastModified()));
        colDate.setCellFactory(col -> new TableCell<>() {
            private final SimpleDateFormat format = new SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.ENGLISH);
            @Override protected void updateItem(Long millis, boolean empty) {
                super.updateItem(millis, empty);
                setText(empty || millis == null ? null : millis > 0 ? format.format(new Date(millis)) : "Unavailable");
            }
        });
        repTable.getColumns().addAll(colName, colSize, colDate);
        colDate.setSortType(TableColumn.SortType.DESCENDING);
        repTable.getSortOrder().setAll(colDate);

        Button btnOpenSelected = scanAction("Open PDF", AegisDesign.Mark.DOC, true);
        btnOpenSelected.disableProperty().bind(repTable.getSelectionModel().selectedItemProperty().isNull());
        btnOpenSelected.setOnAction(e -> {
            File selected = repTable.getSelectionModel().getSelectedItem();
            if (selected == null) return;
            if (!selected.isFile()) {
                refreshTable.run();
                showAlert("Report no longer available", "Aegis couldn't find " + selected.getName() + ".");
                return;
            }
            try {
                Desktop.getDesktop().open(selected.getAbsoluteFile());
            } catch (Exception ex) {
                activity("FAILED", "Open audit PDF", "Windows could not open the PDF.");
                showAlert("Couldn't open PDF", "Open this report in your PDF viewer:\n" + selected.getAbsolutePath());
            }
        });

        Label filename = new Label();
        filename.setMinWidth(0);
        filename.setMaxWidth(Double.MAX_VALUE);
        filename.setStyle("-fx-font-size: 12px; -fx-text-fill: #526681;");
        repTable.getSelectionModel().selectedItemProperty().addListener((obs, oldFile, selected) -> {
            filename.setText(selected == null ? "" : selected.getName());
            filename.setTooltip(selected == null ? null : new Tooltip(selected.getName()));
        });
        HBox actions = new HBox(12, btnOpenSelected, filename);
        actions.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(filename, Priority.ALWAYS);
        certBox.getChildren().addAll(bar, repTable, actions);
        contentArea.getChildren().clear();
        contentArea.getChildren().add(certBox);
    }

    private void attachDiskImageDialog() {
        AegisDialogs.showAttachDiskImageDialog(primaryStage, f -> {
            StorageDevice imgDev = new StorageDevice(f.getAbsolutePath(), f.getName(), "IMG-" + f.length(), f.length(), 512, "Forensic Disk Image", false);
            masterDeviceList.add(0, imgDev);
            updateVisibleDeviceList();
            updateRightInspector(imgDev);
            showDrivesView();
            activity("COMPLETED", "Attach image", "Disk image added to Storage Devices.");
        });
    }

    // =========================================================================
    // CORE OPERATIONS: CARVING & SCANNING FLOW
    // =========================================================================

    /**
     * Shows a professional, non-destructive forensic pre-scan confirmation modal.
     * Guarantees the user explicitly confirms the target media, path, and read-only parameters.
     */
    private void showCarvingConfirmationDialog(StorageDevice dev) {
        String trace = diagnosticOperation("REC");
        if (!checkScanLocation(dev, trace)) return;
        AegisDialogs.showCarvingConfirmationDialog(primaryStage, dev, () -> startCarvingOperation(dev, trace));
    }

    private boolean checkScanLocation(StorageDevice source, String trace) {
        if (RecoveryDestinationGuard.isFileImage(source)) return true;
        if (source != null && source.getParentDevicePath() != null && !source.isLetteredVolume()) {
            diagnostic(trace, "BLOCKED", "SCAN.BLOCKED", "This partition can be inspected but has no supported scan path.");
            showAlert("Partition is review-only", "Select the parent disk, a mounted volume, or a disk image.");
            return false;
        }
        for (Path output : List.of(AegisPaths.evidence(), AegisPaths.reports(),
                AegisPaths.ledger())) {
            var location = RecoveryDestinationGuard.classifyScanLocation(source, output, masterDeviceList);
            if (location == RecoveryDestinationGuard.ScanLocation.DIFFERENT_DISK) continue;
            String reason = location == RecoveryDestinationGuard.ScanLocation.SAME_DISK
                    ? "Aegis would write to the disk you are trying to recover."
                    : "Aegis couldn't verify that this folder is on a different physical drive.";
            diagnostic(trace, "BLOCKED", "SCAN.BLOCKED", reason);
            showAlert("Scan not started", reason + "\n\nOutput: " + output.toAbsolutePath().normalize()
                    + "\n\nRun Aegis from a working folder on a different physical drive, then try again."
                    + " Another drive letter may still be on the same disk.");
            return false;
        }
        return true;
    }

    private void startCarvingOperation(StorageDevice sourceDevice) {
        startCarvingOperation(sourceDevice, diagnosticOperation("REC"));
    }

    private void startCarvingOperation(StorageDevice sourceDevice, String trace) {
        if (!checkScanLocation(sourceDevice, trace)) return;
        recoveryOperationId = trace;
        activeDiagnosticOperation = trace;
        resultsSourceDevice = sourceDevice;
        if (Boolean.getBoolean("aegis.packaged")) {
            String folder = "Recovery-" + java.time.Instant.now().toString().replace(':', '-') + "-" + trace;
            destinationPathField.setText(AegisPaths.root().resolve("Recovered").resolve(folder).toString());
        }
        String sourcePath = sourceDevice.getDevicePath();
        isScanPaused = false;
        isScanCancelled = false;

        showScanningView("Scanning \"" + sourceDevice.getModel() + "\"",
                "0% complete — Searching raw sectors for file signatures", false);

        carvedFileList.clear();
        filteredCarvedFileList.clear();
        final long startTime = System.currentTimeMillis();
        final long[] lastBytes = new long[]{0};
        final long[] lastTime = new long[]{startTime};
        final long[] lastUiUpdate = new long[]{0};
        final double[] smoothedSpeed = new double[]{0};

        Task<List<CarvedFile>> task = new Task<>() {
            @Override
            protected List<CarvedFile> call() throws java.io.IOException {
                diagnostic(trace, "STARTED", "SCAN.START", "Reading raw sectors from a read-only source.");
                File outDir = AegisPaths.evidence().toFile();

                return FileCarver.carveDevice(sourcePath, outDir, (phaseName, currentSector, totalSectors, bytesScanned, totalBytes, filesFound, entropy, latestFound) -> {
                    if (waitIfPausedOrCancelled()) {
                        return;
                    }

                    double pct = totalBytes > 0 && totalBytes != Long.MAX_VALUE ? (double) bytesScanned / totalBytes : 0;
                    long now = System.currentTimeMillis();
                    long activeElapsedMs = Math.max(0, (now - startTime) - totalPausedMs);
                    long timeDelta = now - lastTime[0];

                    if (timeDelta >= 350) {
                        double mbDiff = (bytesScanned - lastBytes[0]) / (1024.0 * 1024.0);
                        double instSpeed = mbDiff / (timeDelta / 1000.0);
                        smoothedSpeed[0] = smoothedSpeed[0] == 0 ? instSpeed : (smoothedSpeed[0] * 0.7 + instSpeed * 0.3);
                        lastBytes[0] = bytesScanned;
                        lastTime[0] = now;
                    }

                    // Throttle UI task queue to 20 FPS to guarantee smooth 60 FPS rendering and prevent event thread freeze
                    if (latestFound == null && (now - lastUiUpdate[0] < 50)) {
                        return;
                    }
                    lastUiUpdate[0] = now;

                    String speedStr = smoothedSpeed[0] > 0.05 ? String.format("%.1f MiB/s", smoothedSpeed[0]) : "Calculating...";
                    long elapsedSec = activeElapsedMs / 1000;
                    String elapsedStr = String.format("%02d:%02d", elapsedSec / 60, elapsedSec % 60);

                    String etaStr = "--:--";
                    if (smoothedSpeed[0] > 0.05 && totalBytes > bytesScanned && totalBytes != Long.MAX_VALUE) {
                        long remBytes = totalBytes - bytesScanned;
                        long remSec = (long) (remBytes / (smoothedSpeed[0] * 1024 * 1024));
                        etaStr = String.format("%dm %02ds", remSec / 60, remSec % 60);
                    }

                    final double measuredSpeed = smoothedSpeed[0];
                    final String finalSpeed = speedStr;
                    final String finalEta = etaStr;
                    final String finalElapsed = elapsedStr;
                    final String currentPhaseText = phaseName;

                    Platform.runLater(() -> {
                        scanProgressBar.setProgress(pct);
                        if (!isScanPaused && !isScanCancelled) scanPhaseBadge.setText(currentPhaseText);

                        String scannedStr = FormatUtil.formatBytes(bytesScanned);

                        scanHeaderSubtitle.setText(String.format("%.1f%% complete \u2014 %d files / %s \u2022 %s elapsed",
                                pct * 100, filesFound, scannedStr, finalElapsed));

                        scanSpeedEtaLabel.setText(String.format("Read speed: %s   |   Time left: %s",
                                finalSpeed, finalEta));

                        scanEntropyLabel.setText(String.format("Entropy: %.2f bits/byte", entropy));

                        if (waveformPane != null) {
                            waveformPane.pushSample(measuredSpeed, totalBytes > 0 && totalBytes != Long.MAX_VALUE ? pct : Double.NaN);
                        }

                        if (latestFound != null) {
                            carvedFileList.add(new CarvedFileItem(latestFound));
                            btnReviewFoundItems.setText("Review found items (" + FormatUtil.formatCompactCount(carvedFileList.size()) + ")");

                            int allCount = carvedFileList.size();
                            int picCount = countTypes(".jpg", ".png");
                            int vidCount = countTypes(".mp4", ".avi");
                            int audCount = countTypes(".mp3", ".wav");
                            int docCount = countTypes(".pdf");
                            int arcCount = countTypes(".zip", ".7z");
                            int othCount = Math.max(0, allCount - (picCount + vidCount + audCount + docCount + arcCount));

                            lblPicturesCount.setText(FormatUtil.formatCompactCount(picCount) + (picCount == 1 ? " file" : " files"));
                            lblVideosCount.setText(FormatUtil.formatCompactCount(vidCount) + (vidCount == 1 ? " file" : " files"));
                            lblAudioCount.setText(FormatUtil.formatCompactCount(audCount) + (audCount == 1 ? " file" : " files"));
                            lblDocumentsCount.setText(FormatUtil.formatCompactCount(docCount) + (docCount == 1 ? " file" : " files"));
                            lblArchivesCount.setText(FormatUtil.formatCompactCount(arcCount) + (arcCount == 1 ? " file" : " files"));
                            lblOtherCount.setText(FormatUtil.formatCompactCount(othCount) + (othCount == 1 ? " file" : " files"));

                            if (lblSideAllCount != null) {
                                lblSideAllCount.setText(FormatUtil.formatCompactCount(allCount));
                                lblSidePicCount.setText(FormatUtil.formatCompactCount(picCount));
                                lblSideVidCount.setText(FormatUtil.formatCompactCount(vidCount));
                                lblSideAudCount.setText(FormatUtil.formatCompactCount(audCount));
                                lblSideDocCount.setText(FormatUtil.formatCompactCount(docCount));
                                lblSideArcCount.setText(FormatUtil.formatCompactCount(arcCount));
                                lblSideOthCount.setText(FormatUtil.formatCompactCount(othCount));
                            }

                            lblRecentDiscovery.setText(String.format("%s elapsed. Found %s%s (%s) @ LBA %,d • %s",
                                    finalElapsed, latestFound.getId(), latestFound.getExtension(), latestFound.getFormattedSize(), latestFound.getStartLba(), finalSpeed));
                        } else {
                            lblRecentDiscovery.setText(String.format("%s elapsed. Deep scanning volume storage sectors (LBA %,d of %,d) • %s",
                                    finalElapsed, currentSector, totalSectors, finalSpeed));
                        }
                    });
                });
            }
        };

        task.setOnSucceeded(e -> {
            if (activeScanTask != task) return;
            List<CarvedFile> results = task.getValue();
            if (isScanCancelled) {

                return;
            }
            diagnostic(trace, "COMPLETE", "SCAN.COMPLETE", results.size() + " file signature(s) found.", Map.of("Results", Integer.toString(results.size())));
            btnReviewFoundItems.setStyle("-fx-background-color: #16a34a; -fx-text-fill: white; -fx-font-weight: 800; -fx-padding: 6 14; -fx-background-radius: 6;");
            showResultsView();
        });

        task.setOnFailed(e -> {
            if (activeScanTask != task || isScanCancelled) return;
            Throwable failure = task.getException();
            diagnostic(trace, "FAILED", "SCAN.FAILED", "The scan did not finish. Any files already written are partial results.");
            carvedFileList.clear();
            filteredCarvedFileList.clear();
            showDrivesView();
            String detail = failure == null || failure.getMessage() == null
                    ? "The source could not be read." : failure.getMessage();
            showAlert("Scan failed", detail + "\n\nAny files written before the failure are partial results."
                    + " Aegis did not switch to copying visible files.");
        });

        activeScanTask = task;
        task.setOnCancelled(e -> diagnostic(trace, "CANCELLED", "SCAN.CANCELLED",
                "The scan was stopped. Any files already written are partial results."));
        activeScanThread = new Thread(task, "AEGIS-CarverTask");
        activeScanThread.setDaemon(true);
        activeScanThread.start();
    }

    private int countTypes(String... exts) {
        int c = 0;
        for (CarvedFileItem item : carvedFileList) {
            for (String ext : exts) {
                if (item.getFile().getExtension().equalsIgnoreCase(ext)) c++;
            }
        }
        return c;
    }

    // =========================================================================
    // EXECUTE RECOVERY & BLOCKCHAIN AUDIT (TRANSITIONS STEP 3 -> STEP 4)
    // =========================================================================
    private boolean confirmSourceDiskSave() {
        ButtonType back = new ButtonType("Go back", ButtonBar.ButtonData.CANCEL_CLOSE);
        ButtonType proceed = new ButtonType("Save here anyway", ButtonBar.ButtonData.OTHER);
        Alert warning = new Alert(Alert.AlertType.WARNING, "", back, proceed);
        warning.initOwner(primaryStage);
        warning.setTitle("Save to a different drive");
        warning.setHeaderText("This folder is on the drive you scanned");
        warning.setContentText("Saving here can overwrite data you may still want to recover. Go back and use Browse to pick a folder on a different physical drive.");
        DialogPane pane = warning.getDialogPane();
        pane.setPrefWidth(480);
        ((Button) pane.lookupButton(back)).setDefaultButton(true);
        ((Button) pane.lookupButton(proceed)).setDefaultButton(false);
        pane.lookupButton(back).requestFocus();
        return warning.showAndWait().orElse(back) == proceed;
    }

    private void executeRecoveryAndAudit() {
        String trace = recoveryOperationId == null ? diagnosticOperation("REC") : recoveryOperationId;
        List<CarvedFile> selectedFiles = new ArrayList<>();
        for (CarvedFileItem item : carvedFileList) {
            if (item.isSelected()) {
                selectedFiles.add(item.getFile());
            }
        }

        if (selectedFiles.isEmpty()) {
            diagnostic(trace, "BLOCKED", "EXPORT.BLOCKED", "No files selected.");
            showAlert("No files selected", "Select one or more recovered files, then choose Recover Selected Evidence.");
            return;
        }

        StorageDevice source = resultsSourceDevice;
        if (source == null) {
            showAlert("Missing scan source", "Run the scan again before exporting evidence.");
            return;
        }

        String destPathStr = destinationPathField.getText().trim();
        if (destPathStr.isEmpty()) {
            showAlert("Choose a destination", "Select a folder before exporting recovered files.");
            return;
        }
        File destDir;
        try {
            var destination = java.nio.file.Path.of(destPathStr);
            if (com.aegis.carver.RecoveryDestinationGuard.isOnSourceDisk(
                    source, destination, masterDeviceList) && !confirmSourceDiskSave()) {
                diagnostic(trace, "CANCELLED", "EXPORT.CANCELLED", "The source-drive warning was declined.");
                return;
            }
            var paths = selectedFiles.stream().map(cf -> java.nio.file.Path.of(cf.getOutputFilePath())).toList();
            diagnostic(trace, "STARTED", "EXPORT.START", selectedFiles.size() + " file(s) selected.");
            destDir = com.aegis.carver.EvidenceExport.copySelected(paths, destination).toFile();
        } catch (com.aegis.carver.EvidenceExport.PartialExportException partial) {
            diagnostic(trace, "FAILED", "EXPORT.PARTIAL", partial.getCopiedCount() + " file(s) saved before export stopped.");
            showAlert("Export did not finish", partial.getCopiedCount() + " file(s) were saved before it stopped."
                    + " No existing files were replaced. Review the destination before trying again.");
            return;
        } catch (Exception ex) {
            diagnostic(trace, "FAILED", "EXPORT.FAILED", "The files could not be saved. Check the destination.");
            showAlert("Export did not finish", "No existing file was replaced. Choose an empty destination folder and try again.");
            return;
        }
        int copiedCount = selectedFiles.size();
        diagnostic(trace, "COMPLETE", "EXPORT.COMPLETE", copiedCount + "/" + selectedFiles.size() + " selected file(s) saved.");

        // 1. Calculate Merkle Root / Aggregate Evidence SHA-256
        StringBuilder combinedHashes = new StringBuilder();
        for (CarvedFile cf : selectedFiles) {
            if (cf.getSha256Hash() != null) combinedHashes.append(cf.getSha256Hash());
        }
        String evidenceMerkleHash = com.aegis.util.HashUtil.calculateSHA256(combinedHashes.toString());

        // 2. Record to Immutable Blockchain Ledger
        AuditBlockchain.Block block = recordAuditSafely(trace,
                "EVIDENCE_RECOVERY",
                source.getModel(),
                "Raw Sector Magic-Byte Carving",
                evidenceMerkleHash,
                copiedCount + " of " + selectedFiles.size() + " forensic file(s) recovered to " + destDir.getAbsolutePath(),
                Map.of("Export", copiedCount + "/" + selectedFiles.size() + " selected files saved",
                        "PDF", "Not generated")
        );

        // 3. Generate Official PDF Certificate of Evidence Recovery
        File cert = block == null ? null : ReportGenerator.generateRecoveryCertificate(
                source, selectedFiles, block.getHash(), AegisPaths.reports().toFile());
        refreshReports();
        if (block == null) {
            diagnostic(trace, "SKIPPED", "REPORT.SKIPPED", "No PDF generated: ledger entry was not saved.");
        } else {
            diagnostic(trace, cert == null ? "FAILED" : "COMPLETE", cert == null ? "REPORT.WRITE_FAILED" : "REPORT.SAVED",
                    cert == null ? "PDF was not saved." : "Recovery report saved.");
        }

        long totalSize = 0;
        for (CarvedFile cf : selectedFiles) totalSize += cf.getLengthBytes();
        String sz = FormatUtil.formatBytes(totalSize);

        // 4. Transition to Step 4 Success Screen
        showRecoveryComplete(copiedCount, sz, source.getModel(), destDir, cert, block);
        if (block == null) showAuditWarning("Files saved. Audit not saved; no PDF created.");
        else if (cert == null) showAuditWarning("Files and audit entry saved. PDF not saved.");
    }

    // =========================================================================
    // SANITIZATION OPERATION (STEP 1 -> STEP 2 -> STEP 4)
    // =========================================================================
    private void promptAndSanitizeDrive(StorageDevice dev) {
        if (!isDiskImage(dev)) {
            activity("BLOCKED", "Disk image erase", "Physical drives cannot be erased.");
            showAlert("Physical wiping disabled", "Only a disposable .img or .raw file can be overwritten in this build.");
            return;
        }
        AegisDialogs.confirmImageErase(dev, comboSanitizerStandard.getValue(), standard -> startDriveSanitization(dev, standard));
    }

    private void startDriveSanitization(StorageDevice dev, SanitizationStandard standard) {
        String trace = diagnosticOperation("IMG");
        activeDiagnosticOperation = trace;
        showScanningView("Sanitizing \"" + dev.getModel() + "\"", "Executing " + standard.getDisplayName(), true);

        final long startTime = System.currentTimeMillis();
        final long[] lastBytes = new long[]{0};
        final long[] lastTime = new long[]{startTime};
        final double[] smoothedSpeed = new double[]{0};

        final double[] lastMeasuredEntropy = new double[]{-1.0};

        Task<Boolean> task = new Task<>() {
            @Override
            protected Boolean call() {
                diagnostic(trace, "STARTED", "IMAGE_ERASE.START", "Overwriting the selected disk image.");
                return DriveEraser.sanitizeDrive(dev, standard, (pass, totalPasses, bytesWritten, totalBytes, entropy, pattern) -> {
                    if (waitIfPausedOrCancelled()) {
                        return;
                    }
                    lastMeasuredEntropy[0] = entropy;
                    double pct = totalBytes > 0 ? (double) bytesWritten / totalBytes : 0;
                    long now = System.currentTimeMillis();
                    long activeElapsedMs = Math.max(0, (now - startTime) - totalPausedMs);
                    long timeDelta = now - lastTime[0];

                    if (timeDelta >= 700) {
                        double mbDiff = (bytesWritten - lastBytes[0]) / (1024.0 * 1024.0);
                        double instSpeed = mbDiff / (timeDelta / 1000.0);
                        smoothedSpeed[0] = smoothedSpeed[0] == 0 ? instSpeed : (smoothedSpeed[0] * 0.75 + instSpeed * 0.25);
                        lastBytes[0] = bytesWritten;
                        lastTime[0] = now;
                    }

                    String speedStr = smoothedSpeed[0] > 0.05 ? String.format("%.1f MiB/s", smoothedSpeed[0]) : "Calculating...";
                    String etaStr = "--:--";
                    if (smoothedSpeed[0] > 0.05 && totalBytes > bytesWritten) {
                        long remBytes = totalBytes - bytesWritten;
                        long remSec = (long) (remBytes / (smoothedSpeed[0] * 1024 * 1024));
                        etaStr = String.format("%dm %02ds", remSec / 60, remSec % 60);
                    } else if (pct >= 0.999) {
                        etaStr = "Finalizing";
                    }

                    long elapsedSec = activeElapsedMs / 1000;
                    String elapsedStr = String.format("%02d:%02d", elapsedSec / 60, elapsedSec % 60);

                    final double measuredSpeed = smoothedSpeed[0];
                    final String finalSpeed = speedStr;
                    final String finalEta = etaStr;
                    final String finalElapsed = elapsedStr;

                    Platform.runLater(() -> {
                        scanProgressBar.setProgress(pct);
                        if (!isScanPaused && !isScanCancelled) scanPhaseBadge.setText(String.format("Overwrite pass %d of %d", pass, totalPasses));
                        scanHeaderSubtitle.setText(String.format("Pass %d/%d (%s) • %.1f%% • %,d MB / %,d MB",
                                pass, totalPasses, pattern, pct * 100, bytesWritten / (1024 * 1024), totalBytes / (1024 * 1024)));
                        scanSpeedEtaLabel.setText(String.format("Write Throughput: %s • Elapsed: %s • ETA: %s • Overwrite Buffer: %,d MB / %,d MB",
                                finalSpeed, finalElapsed, finalEta, bytesWritten / (1024 * 1024), totalBytes / (1024 * 1024)));

                        scanEntropyLabel.setText(String.format("Entropy: %.2f bits/byte", entropy));
                        if (waveformPane != null) {
                            waveformPane.pushSample(measuredSpeed, totalPasses > 0 && totalBytes > 0 ? (pass - 1 + pct) / totalPasses : Double.NaN);
                        }
                    });
                });
            }
        };

        task.setOnSucceeded(e -> {
            if (activeScanTask != task || isScanCancelled) return;
            boolean success = Boolean.TRUE.equals(task.getValue());
            if (success) {
                diagnostic(trace, "COMPLETE", "IMAGE_ERASE.VERIFIED", "Final overwrite readback verified.");
                AuditBlockchain.Block block = recordAuditSafely(trace, "DISK_IMAGE_OVERWRITE",
                        dev.getModel(), standard.getDisplayName(), "Not recorded",
                        "Final pass verified on an image file only. No physical drive was wiped.");
                showSuccessScreen("Disk image overwritten", dev.getFormattedSize() + " image file",
                        dev.getModel(), dev.getDevicePath(), null, block);
                if (block == null) showAuditWarning("Image overwritten. Audit not saved.");
            } else {
                diagnostic(trace, "FAILED", "IMAGE_ERASE.FAILED", "The overwrite was not verified.");
                showSanitizerDedicatedView();
                showAlert("Image overwrite not verified", "The image may have been partially changed. No report was issued.");
            }
        });
        task.setOnFailed(e -> {
            if (activeScanTask != task || isScanCancelled) return;
            diagnostic(trace, "FAILED", "IMAGE_ERASE.FAILED", "The overwrite did not finish.");
            showAlert("Image overwrite failed", "No certificate was issued.");
            showSanitizerDedicatedView();
        });

        activeScanTask = task;
        task.setOnCancelled(e -> diagnostic(trace, "CANCELLED", "IMAGE_ERASE.CANCELLED", "The image may already have been partly overwritten."));
        activeScanThread = new Thread(task, "AEGIS-SanitizeTask");
        activeScanThread.setDaemon(true);
        activeScanThread.start();
    }

    private void runFullBenchmarkDemo() {
        activity("STARTED", "Sample Disk", "Preparing a synthetic disk image.");

        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {
                File mockImage = java.nio.file.Files.createTempFile("aegis-sample-", ".raw").toFile();
                mockImage.deleteOnExit();
                FileCarver.generateSyntheticEvidenceDisk(mockImage);

                Platform.runLater(() -> {
                    StorageDevice mockDev = new StorageDevice(mockImage.getAbsolutePath(), "Mock Synthetic Evidence Disk (10 MB)", "SIH-DEMO-001", mockImage.length(), 512, "Synthetic", false);
                    masterDeviceList.add(0, mockDev);
                    updateVisibleDeviceList();
                    drivesTable.getSelectionModel().select(mockDev);
                    updateRightInspector(mockDev);
                    activity("COMPLETED", "Sample Disk", "Synthetic disk image ready.");
                    showCarvingConfirmationDialog(mockDev);
                });

                return null;
            }
        };

        task.setOnFailed(e -> {
            activity("FAILED", "Sample Disk", "Aegis could not prepare the sample.");
            showAlert("Sample Disk failed", "Aegis could not create the sample image.");
        });
        Thread sampleWorker = new Thread(task, "AEGIS-SampleDisk");
        sampleWorker.setDaemon(true);
        sampleWorker.start();
    }

    private Node createTableLoadingPlaceholder() {
        VBox box = new VBox(10);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(30, 20, 30, 20));

        ProgressIndicator spinner = new ProgressIndicator();
        spinner.setPrefSize(30, 30);
        spinner.setMinSize(30, 30);
        spinner.setMaxSize(30, 30);
        spinner.setStyle("-fx-progress-color: #0071e3;");

        Label title = new Label("Scanning storage controllers & physical drives...");
        title.setStyle("-fx-font-family: -apple-system, 'SF Pro Display', 'Segoe UI', system-ui, sans-serif; " +
                "-fx-font-size: 13.5px; -fx-font-weight: 600; -fx-text-fill: #1d1d1f;");

        Label subtitle = new Label("Probing NVMe, SATA, USB bus controllers and partition tables...");
        subtitle.setStyle("-fx-font-family: 'System'; " +
                "-fx-font-size: 11.5px; -fx-text-fill: #86868b;");

        box.getChildren().addAll(spinner, title, subtitle);
        return box;
    }

    private Node createTableEmptyPlaceholder() {
        VBox box = new VBox(8);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(30, 20, 30, 20));

        Node diskIcon = AegisUiComponents.createVectorHardDriveIcon(34);

        Label title = new Label("No storage devices found");
        title.setStyle("-fx-font-family: -apple-system, 'SF Pro Display', 'Segoe UI', system-ui, sans-serif; " +
                "-fx-font-size: 13.5px; -fx-font-weight: 600; -fx-text-fill: #1d1d1f;");

        Label subtitle = new Label("Connect an external USB drive or click '+ Attach disk image...' to begin.");
        subtitle.setStyle("-fx-font-family: 'System'; " +
                "-fx-font-size: 11.5px; -fx-text-fill: #86868b;");

        box.getChildren().addAll(diskIcon, title, subtitle);
        return box;
    }

    private Thread deviceHotplugWatcher;
    private volatile boolean isWatcherActive = true;
    private volatile boolean isRefreshingDevices = false;

    private void startDeviceHotplugWatcher() {
        deviceHotplugWatcher = new Thread(() -> {
            String previousState = getDeviceFingerprint();
            while (isWatcherActive) {
                try {
                    // Ultra-fast 250ms polling (< 0.01ms CPU time via Win32 logical drives)
                    Thread.sleep(250);
                    if (!isWatcherActive) break;

                    String currentState = getDeviceFingerprint();
                    if (!currentState.equals(previousState)) {
                        previousState = currentState;
                        StorageDetector.invalidateCache();
                        Platform.runLater(() -> {
                            diagnostic("SESSION", "INFO", "INVENTORY.CHANGED", "Storage change detected; refreshing inventory.");
                            refreshStorageDevices(true); // Smooth, non-disruptive update
                        });
                    }
                } catch (InterruptedException e) {
                    break;
                } catch (Exception ignored) {}
            }
        }, "AEGIS-HotplugWatcher");
        deviceHotplugWatcher.setDaemon(true);
        deviceHotplugWatcher.start();
    }

    private String getDeviceFingerprint() {
        StringBuilder sb = new StringBuilder();
        File[] roots = File.listRoots();
        if (roots != null) {
            for (File r : roots) {
                try {
                    sb.append(r.getAbsolutePath()).append(':').append(r.canRead() ? r.getTotalSpace() : 0).append(';');
                } catch (Exception ignored) {}
            }
        }
        return sb.toString();
    }

    private void refreshStorageDevices() {
        refreshStorageDevices(false);
    }

    private void refreshStorageDevices(boolean isAuto) {
        if (isRefreshingDevices) return;
        isRefreshingDevices = true;

        if (!isAuto) {
            if (drivesTable != null && deviceList.isEmpty()) {
                drivesTable.setPlaceholder(createTableLoadingPlaceholder());
            }
            if (btnRefresh != null) {
                btnRefresh.setDisable(true);
                btnRefresh.setText(" Scanning...");
                ProgressIndicator spinner = new ProgressIndicator();
                spinner.setPrefSize(13, 13);
                spinner.setMinSize(13, 13);
                spinner.setMaxSize(13, 13);
                btnRefresh.setGraphic(spinner);
            }
            if (tableItemCountLabel != null && deviceList.isEmpty()) {
                tableItemCountLabel.setText("Scanning storage controllers & physical drives...");
                tableItemCountLabel.setStyle("-fx-font-family: 'System'; " +
                        "-fx-font-size: 12.5px; -fx-font-weight: 500; -fx-text-fill: #0071e3;");
            }
        }

        Task<List<StorageDevice>> task = new Task<>() {
            @Override
            protected List<StorageDevice> call() {
                return StorageDetector.detectDevices(isAuto);
            }
        };

        task.setOnSucceeded(e -> {
            isRefreshingDevices = false;
            List<StorageDevice> images = masterDeviceList.stream().filter(AegisApp::isDiskImage).toList();
            masterDeviceList.clear();
            masterDeviceList.addAll(images);
            if (task.getValue() != null) {
                masterDeviceList.addAll(task.getValue());
            }
            updateVisibleDeviceList();
            if (drivesTable != null) {
                drivesTable.setPlaceholder(createTableEmptyPlaceholder());
                drivesTable.refresh();
            }
            if (btnRefresh != null) {
                btnRefresh.setDisable(false);
                btnRefresh.setText("\u21BB Refresh");
                btnRefresh.setGraphic(null);
                btnRefresh.setStyle("-fx-background-color: transparent; -fx-text-fill: #0071e3; -fx-font-size: 11.5px; -fx-font-weight: 600; -fx-cursor: hand; -fx-padding: 3 8; -fx-background-radius: 6;");
            }
            diagnostic("SESSION", "COMPLETE", "INVENTORY.REFRESH", masterDeviceList.size() + " item(s) listed.");
        });

        task.setOnFailed(e -> {
            isRefreshingDevices = false;
            if (drivesTable != null) {
                drivesTable.setPlaceholder(createTableEmptyPlaceholder());
            }
            if (tableItemCountLabel != null) {
                tableItemCountLabel.setText(deviceList.size() + " item(s)");
                tableItemCountLabel.setStyle("-fx-font-family: 'System'; " +
                        "-fx-font-size: 12.5px; -fx-font-weight: 500; -fx-text-fill: #6e6e73;");
            }
            if (btnRefresh != null) {
                btnRefresh.setDisable(false);
                btnRefresh.setText("\u21BB Refresh");
                btnRefresh.setGraphic(null);
                btnRefresh.setStyle("-fx-background-color: transparent; -fx-text-fill: #0071e3; -fx-font-size: 11.5px; -fx-font-weight: 600; -fx-cursor: hand; -fx-padding: 3 8; -fx-background-radius: 6;");
            }
            activity("FAILED", "Drive detection", "Windows inventory could not be refreshed.");
        });

        Thread th = new Thread(task, "AEGIS-DeviceRefreshTask");
        th.setDaemon(true);
        th.start();
    }

    private static String auditReportTitle(File file) {
        String name = file.getName();
        String normalized = name.toLowerCase(Locale.ROOT);
        if (normalized.matches("evidence_recovery_certificate_[0-9]+\\.pdf")) return "Recovery certificate";
        if (normalized.matches("sanitization_certificate_[0-9]+\\.pdf")) return "Sanitization certificate";
        return name;
    }

    private void refreshReports() {
        File dir = AegisPaths.reports().toFile();
        File[] files = dir.listFiles(file -> file.isFile()
                && file.getName().toLowerCase(Locale.ROOT).endsWith(".pdf"));
        if (files == null) {
            reportList.clear();
            return;
        }
        Arrays.sort(files, Comparator.comparingLong(File::lastModified).reversed().thenComparing(File::getName));
        reportList.setAll(files);
    }

    private void showAlert(String title, String content) {
        AegisDialogs.showInfoAlert(title, content);
    }

    private void applyModernTheme(Scene scene) {
        try {
            java.net.URL cssUrl = getClass().getResource("/style.css");
            if (cssUrl != null) {
                scene.getStylesheets().add(cssUrl.toExternalForm());
            } else {
                System.err.println("[WARN] Stylesheet /style.css not found on classpath.");
            }
        } catch (Exception e) {
            System.err.println("[WARN] Failed to load /style.css: " + e.getMessage());
        }
    }
}
