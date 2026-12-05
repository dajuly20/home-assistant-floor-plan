package com.shmuelzon.HomeAssistantFloorPlan;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.ComponentOrientation;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.ItemEvent;
import java.awt.event.ItemListener;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.stream.Collectors;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.TimeZone;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.swing.ActionMap;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.JTree;
import javax.swing.SpinnerDateModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.border.LineBorder;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import javax.swing.event.DocumentEvent;
import javax.swing.plaf.basic.BasicTreeUI;
import javax.swing.text.DateFormatter;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeCellRenderer;
import javax.swing.tree.TreePath;

import com.eteks.sweethome3d.model.Camera;
import com.eteks.sweethome3d.model.UserPreferences;
import com.eteks.sweethome3d.swing.AutoCommitSpinner;
import com.eteks.sweethome3d.swing.FileContentManager;
import com.eteks.sweethome3d.swing.ResourceAction;
import com.eteks.sweethome3d.swing.SwingTools;
import com.eteks.sweethome3d.tools.OperatingSystem;
import com.eteks.sweethome3d.viewcontroller.ContentManager;
import com.eteks.sweethome3d.viewcontroller.DialogView;
import com.eteks.sweethome3d.viewcontroller.View;

@SuppressWarnings("serial")
public class Panel extends JPanel implements DialogView {
    private enum ActionType {BROWSE, START, STOP, CLOSE}

    final TimeZone timeZone = TimeZone.getTimeZone("UTC");
    private static Panel currentPanel;
    private UserPreferences preferences;
    private Controller controller;
    private ResourceBundle resource;
    private ExecutorService renderExecutor;
    private JLabel detectedLightsLabel;
    private JTree detectedLightsTree;
    private JLabel otherEntitiesLabel;
    private JTree otherEntitiesTree;
    private JLabel cameraLabel;
    private JComboBox<com.eteks.sweethome3d.model.Camera> cameraComboBox;
    private JLabel resolutionLabel;
    private JTextField resolutionTextField;
    private JLabel lightMixingModeLabel;
    private JComboBox<Controller.LightMixingMode> lightMixingModeComboBox;
    private JLabel sensitivityLabel;
    private JSpinner sensitivitySpinner;
    private JLabel rendererLabel;
    private JComboBox<Controller.Renderer> rendererComboBox;
    private JLabel qualityLabel;
    private JComboBox<Controller.Quality> qualityComboBox;
    private JLabel baseFolderLabel;
    private JTextField baseFolderTextField;
    private JLabel outputDirectoryLabel;
    private JTextField outputDirectoryTextField;
    private JLabel renderTimeLabel;
    private SpinnerDateModel renderTimeModel;
    private JSpinner renderTimeSpinner;
    private JCheckBox nightRenderCheckbox;
    private SpinnerDateModel nightRenderTimeModel;
    private JSpinner nightRenderTimeSpinner;

    private JLabel imageFormatLabel;
    private JComboBox<Controller.ImageFormat> imageFormatComboBox;
    private JButton outputDirectoryBrowseButton;
    private JButton outputDirectoryOpenButton;
    private FileContentManager outputDirectoryChooser;
    private JCheckBox useExistingRendersCheckbox;
    private JProgressBar progressBar;
    private JButton startButton;
    private JButton closeButton;
    private long renderStartTime;
    private EntityBrowser entityBrowser;

    private class EntityNode {
        public Entity entity;
        public List<String> attributes;

        public EntityNode(Entity entity) {
            this.entity = entity;
        }

        @Override
        public String toString() {
            List<String> attributes = attributesList();
            if (attributes.size() == 0)
                return entity.getName();
            return entity.getName() + " " + attributes.toString();
        }

        private List<String> attributesList() {
            attributes = new ArrayList<>();

            if (entity.getAlwaysOn())
                attributes.add(resource.getString("HomeAssistantFloorPlan.Panel.attributes.alwaysOn.text"));
            if (entity.getIsRgb())
                attributes.add(resource.getString("HomeAssistantFloorPlan.Panel.attributes.isRgb.text"));
            if (entity.getDisplayFurnitureCondition() != Entity.DisplayFurnitureCondition.ALWAYS)
                attributes.add(resource.getString("HomeAssistantFloorPlan.Panel.attributes.displayByState.text"));
            if (entity.getOpenFurnitureCondition() != Entity.OpenFurnitureCondition.ALWAYS)
                attributes.add(resource.getString("HomeAssistantFloorPlan.Panel.attributes.openByState.text"));

            return attributes;
        }
    }

    public Panel(UserPreferences preferences, ClassLoader classLoader, Controller controller) {
        super(new GridBagLayout());
        this.preferences = preferences;
        this.controller = controller;

        resource = ResourceBundle.getBundle("com.shmuelzon.HomeAssistantFloorPlan.ApplicationPlugin", Locale.getDefault(), classLoader);
        createActions();
        createComponents();
        layoutComponents();
    }

    private void createActions() {
        final ActionMap actions = getActionMap();
        actions.put(ActionType.BROWSE, new ResourceAction(preferences, Panel.class, ActionType.BROWSE.name(), true) {
            @Override
            public void actionPerformed(ActionEvent ev) {
                showBrowseDialog();
            }
        });
        actions.put(ActionType.START, new ResourceAction(preferences, Panel.class, ActionType.START.name(), true) {
            @Override
            public void actionPerformed(ActionEvent ev) {
                Camera selectedCamera = (Camera) cameraComboBox.getSelectedItem();
                if (selectedCamera == null || (selectedCamera.getName() == null || selectedCamera.getName().isEmpty())) {
                    int ok = JOptionPane.showConfirmDialog(Panel.this,
                        "<html>No named camera perspective is selected.<br>" +
                        "Using an unnamed camera may produce unexpected results.<br><br>" +
                        "Continue anyway?</html>",
                        resource.getString("HomeAssistantFloorPlan.Plugin.NAME"),
                        JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
                    if (ok != JOptionPane.YES_OPTION) return;
                }
                renderExecutor = Executors.newSingleThreadExecutor();
                renderStartTime = System.currentTimeMillis();
                final JDialog progressWindow = showRenderProgressWindow();
                renderExecutor.execute(new Runnable() {
                    public void run() {
                        setComponentsEnabled(false);
                        try {
                            controller.render();
                            EventQueue.invokeLater(new Runnable() {
                                public void run() {
                                    progressWindow.dispose();
                                    setComponentsEnabled(true);
                                    renderExecutor = null;
                                    long elapsedSec = (System.currentTimeMillis() - renderStartTime) / 1000;
                                    String elapsedStr = String.format("%02d:%02d", elapsedSec / 60, elapsedSec % 60);
                                    int choice = JOptionPane.showConfirmDialog(Panel.this,
                                        resource.getString("HomeAssistantFloorPlan.Panel.info.finishedRendering.text")
                                            + " (" + elapsedStr + ")\n" + resource.getString("HomeAssistantFloorPlan.Panel.info.openFolder.text"),
                                        resource.getString("HomeAssistantFloorPlan.Plugin.NAME"),
                                        JOptionPane.YES_NO_OPTION, JOptionPane.INFORMATION_MESSAGE);
                                    if (choice == JOptionPane.YES_OPTION) {
                                        try {
                                            java.io.File openDir = new java.io.File(controller.getEffectiveOutputDirectory()).getParentFile();
                                            if (openDir != null) openDir = openDir.getParentFile();
                                            if (openDir == null) openDir = new java.io.File(controller.getEffectiveOutputDirectory());
                                            java.awt.Desktop.getDesktop().open(openDir);
                                        } catch (Exception ex) {
                                            JOptionPane.showMessageDialog(Panel.this,
                                                "Could not open folder: " + ex.getMessage(),
                                                resource.getString("HomeAssistantFloorPlan.Panel.error.title"),
                                                JOptionPane.ERROR_MESSAGE);
                                        }
                                    }
                                }
                            });
                        } catch (InterruptedException e) {
                            EventQueue.invokeLater(new Runnable() {
                                public void run() {
                                    progressWindow.dispose();
                                    setComponentsEnabled(true);
                                    renderExecutor = null;
                                }
                            });
                        } catch (Exception e) {
                            EventQueue.invokeLater(new Runnable() {
                                public void run() {
                                    progressWindow.dispose();
                                    setComponentsEnabled(true);
                                    renderExecutor = null;
                                    JOptionPane.showMessageDialog(Panel.this,
                                        resource.getString("HomeAssistantFloorPlan.Panel.error.failedRendering.text") + " " + e,
                                        resource.getString("HomeAssistantFloorPlan.Panel.error.title"),
                                        JOptionPane.ERROR_MESSAGE);
                                }
                            });
                        }
                    }
                });
            }
        });
        actions.put(ActionType.STOP, new ResourceAction(preferences, Panel.class, ActionType.STOP.name(), true) {
            @Override
            public void actionPerformed(ActionEvent ev) {
                stop();
            }
        });
        actions.put(ActionType.CLOSE, new ResourceAction(preferences, Panel.class, ActionType.CLOSE.name(), true) {
            @Override
            public void actionPerformed(ActionEvent ev) {
                stop();
                close();
            }
        });
    }

    private void showBrowseDialog() {
        final String selectedDirectory =
        outputDirectoryChooser.showSaveDialog(this, resource.getString("HomeAssistantFloorPlan.Panel.outputDirectory.title"), ContentManager.ContentType.PHOTOS_DIRECTORY, outputDirectoryTextField.getText());
        if (selectedDirectory != null)
            outputDirectoryTextField.setText(selectedDirectory);
    }

    private JTree createTree(String rootName) {
        final JTree tree = new JTree(new DefaultMutableTreeNode(rootName)) {
            @Override
            protected void setExpandedState(TreePath path, boolean state) {
                if (state) {
                    super.setExpandedState(path, state);
                }
            }
        };
        tree.addMouseListener(new java.awt.event.MouseAdapter() {
            public void mouseClicked(java.awt.event.MouseEvent event) {
                if (!tree.isEnabled())
                    return;

                TreePath selectedPath = tree.getSelectionPath();
                if (selectedPath == null)
                    return;

                DefaultMutableTreeNode node = (DefaultMutableTreeNode)selectedPath.getLastPathComponent();
                if (!node.isLeaf()) {
                    tree.clearSelection();
                    return;
                }

                EntityNode entityNode = (EntityNode)node.getUserObject();
                openEntityOptionsPanel(entityNode.entity);
            }
        });
        tree.addMouseMotionListener(new java.awt.event.MouseMotionAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                if (!tree.isEnabled())
                    return;

                TreePath path = tree.getPathForLocation(e.getX(), e.getY());

                if (path != null && ((DefaultMutableTreeNode)path.getLastPathComponent()).isLeaf()) {
                    tree.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                    tree.setSelectionPath(path);
                } else {
                    tree.setCursor(Cursor.getDefaultCursor());
                    tree.clearSelection();
                }
            }
        });
        tree.putClientProperty("JTree.lineStyle", "Angled");
        tree.setUI(new BasicTreeUI() {
            @Override
            protected boolean shouldPaintExpandControl(TreePath path, int row, boolean isExpanded, boolean hasBeenExpanded, boolean isLeaf) {
                return false;
            }
        });
        DefaultTreeCellRenderer renderer = (DefaultTreeCellRenderer)tree.getCellRenderer();
        renderer.setLeafIcon(null);
        renderer.setOpenIcon(null);
        renderer.setClosedIcon(null);
        tree.setBorder(LineBorder.createGrayLineBorder());
        tree.setVisibleRowCount(20);

        return tree;
    }

    private void createComponents() {
        final ActionMap actionMap = getActionMap();

        entityBrowser = new EntityBrowser(this, controller, resource, this::openEntityOptionsPanel);
        detectedLightsLabel = entityBrowser.getDetectedLightsLabel();
        detectedLightsTree = entityBrowser.getDetectedLightsTree();
        otherEntitiesLabel = entityBrowser.getOtherEntitiesLabel();
        otherEntitiesTree = entityBrowser.getOtherEntitiesTree();

        cameraLabel = new JLabel("Camera:");
        cameraComboBox = new JComboBox<>(controller.getAvailableCameras().toArray(new Camera[0]));
        // Match camera by name since setSelectedItem uses object identity
        Camera savedCamera = controller.getSelectedCamera();
        String savedCameraName = savedCamera != null ? savedCamera.getName() : null;
        for (int i = 0; i < cameraComboBox.getItemCount(); i++) {
            Camera cam = cameraComboBox.getItemAt(i);
            String camName = cam.getName();
            // Match by name, or match unnamed cameras by position
            if ((savedCameraName != null && savedCameraName.equals(camName)) ||
                (savedCameraName == null && camName == null &&
                 Math.abs(cam.getX() - savedCamera.getX()) < 0.01f &&
                 Math.abs(cam.getY() - savedCamera.getY()) < 0.01f)) {
                cameraComboBox.setSelectedIndex(i);
                break;
            }
        }
        cameraComboBox.setRenderer(new DefaultListCellRenderer() {
            public Component getListCellRendererComponent(JList<?> jList, Object o, int i, boolean b, boolean b1) {
                super.getListCellRendererComponent(jList, o, i, b, b1);
                if (o instanceof Camera) {
                    Camera cam = (Camera) o;
                    String name = cam.getName();
                    setText(name != null && !name.isEmpty() ? name : "(unnamed camera)");
                }
                return this;
            }
        });
        cameraComboBox.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent ev) {
                Camera selected = (Camera) cameraComboBox.getSelectedItem();
                if (selected != null)
                    controller.setSelectedCamera(selected);
            }
        });

        resolutionLabel = new JLabel("Resolution:");
        resolutionTextField = new JTextField(controller.getRenderWidth() + " x " + controller.getRenderHeight(), 12);
        resolutionTextField.addActionListener(e -> applyResolution());
        resolutionTextField.addFocusListener(new FocusAdapter() {
            public void focusLost(FocusEvent e) { applyResolution(); }
        });

        lightMixingModeLabel = new JLabel();
        lightMixingModeLabel.setText(resource.getString("HomeAssistantFloorPlan.Panel.lightMixingModeLabel.text"));
        lightMixingModeComboBox = new JComboBox<Controller.LightMixingMode>(Controller.LightMixingMode.values());
        lightMixingModeComboBox.setSelectedItem(controller.getLightMixingMode());
        lightMixingModeComboBox.setRenderer(new DefaultListCellRenderer() {
            public Component getListCellRendererComponent(JList<?> jList, Object o, int i, boolean b, boolean b1) {
                Component rendererComponent = super.getListCellRendererComponent(jList, o, i, b, b1);
                setText(resource.getString(String.format("HomeAssistantFloorPlan.Panel.lightMixingModeComboBox.%s.text", ((Controller.LightMixingMode)o).name())));
                return rendererComponent;
            }
        });
        lightMixingModeComboBox.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent ev) {
                controller.setLightMixingMode((Controller.LightMixingMode)lightMixingModeComboBox.getSelectedItem());
            }
        });

        sensitivityLabel = new JLabel();
        sensitivityLabel.setText(resource.getString("HomeAssistantFloorPlan.Panel.sensitivityLabel.text"));
        final SpinnerNumberModel sensitivitySpinnerModel = new SpinnerNumberModel(15, 0, 100, 1);
        sensitivitySpinner = new AutoCommitSpinner(sensitivitySpinnerModel);
        sensitivitySpinnerModel.setValue(controller.getSensitivity());
        sensitivitySpinner.addChangeListener(new ChangeListener() {
            public void stateChanged(ChangeEvent ev) {
              controller.setSensitivity(((Number)sensitivitySpinner.getValue()).intValue());
            }
        });

        rendererLabel = new JLabel();
        rendererLabel.setText(resource.getString("HomeAssistantFloorPlan.Panel.rendererLabel.text"));
        rendererComboBox = new JComboBox<Controller.Renderer>(Controller.Renderer.values());
        rendererComboBox.setSelectedItem(controller.getRenderer());
        rendererComboBox.setRenderer(new DefaultListCellRenderer() {
            public Component getListCellRendererComponent(JList<?> jList, Object o, int i, boolean b, boolean b1) {
                Component rendererComponent = super.getListCellRendererComponent(jList, o, i, b, b1);
                setText(resource.getString(String.format("HomeAssistantFloorPlan.Panel.rendererComboBox.%s.text", ((Controller.Renderer)o).name())));
                return rendererComponent;
            }
        });
        rendererComboBox.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent ev) {
                controller.setRenderer((Controller.Renderer)rendererComboBox.getSelectedItem());
            }
        });

        qualityLabel = new JLabel();
        qualityLabel.setText(resource.getString("HomeAssistantFloorPlan.Panel.qualityLabel.text"));
        qualityComboBox = new JComboBox<Controller.Quality>(Controller.Quality.values());
        qualityComboBox.setSelectedItem(controller.getQuality());
        qualityComboBox.setRenderer(new DefaultListCellRenderer() {
            public Component getListCellRendererComponent(JList<?> jList, Object o, int i, boolean b, boolean b1) {
                Component rendererComponent = super.getListCellRendererComponent(jList, o, i, b, b1);
                setText(resource.getString(String.format("HomeAssistantFloorPlan.Panel.qualityComboBox.%s.text", ((Controller.Quality)o).name())));
                return rendererComponent;
            }
        });
        qualityComboBox.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent ev) {
                controller.setQuality((Controller.Quality)qualityComboBox.getSelectedItem());
            }
        });

        List<Long> renderingTimes = controller.getRenderDateTimes();
        renderTimeLabel = new JLabel();
        renderTimeLabel.setText(resource.getString("HomeAssistantFloorPlan.Panel.renderTimeLabel.text"));
        ChangeListener renderTimeChangeListener = new ChangeListener() {
            public void stateChanged(ChangeEvent ev) {
                List<Long> renderingTimes = new ArrayList<>();
                LocalDate date = ((Date)renderTimeSpinner.getValue()).toInstant().atZone(timeZone.toZoneId()).toLocalDate();
                long timestamp = ((Date)renderTimeSpinner.getValue()).getTime();

                renderingTimes.add(timestamp);
                if (nightRenderTimeSpinner.isVisible()) {
                    LocalTime nightTime = ((Date)nightRenderTimeSpinner.getValue()).toInstant().atZone(timeZone.toZoneId()).toLocalTime();
                    long nightTimestamp = date.atTime(nightTime).atZone(timeZone.toZoneId()).toInstant().toEpochMilli();
                    if (timestamp != nightTimestamp)
                        renderingTimes.add(nightTimestamp);
                }

                controller.setRenderDateTimes(new ArrayList<>(renderingTimes));
            }
        };
        renderTimeModel = new SpinnerDateModel();
        renderTimeSpinner = new JSpinner(renderTimeModel);
        final JSpinner.DateEditor timeEditor = new JSpinner.DateEditor(renderTimeSpinner);
        timeEditor.getFormat().setTimeZone(timeZone);
        java.text.SimpleDateFormat localDtFmt = (java.text.SimpleDateFormat)
            java.text.DateFormat.getDateTimeInstance(
                java.text.DateFormat.SHORT, java.text.DateFormat.SHORT, Locale.getDefault());
        timeEditor.getFormat().applyPattern(localDtFmt.toPattern());
        timeEditor.getTextField().setHorizontalAlignment(JTextField.RIGHT);
        renderTimeSpinner.setEditor(timeEditor);
        final DateFormatter timeFormatter = (DateFormatter)timeEditor.getTextField().getFormatter();
        timeFormatter.setAllowsInvalid(false);
        timeFormatter.setOverwriteMode(true);
        renderTimeModel.setValue(new Date(renderingTimes.get(0)));
        renderTimeSpinner.addChangeListener(renderTimeChangeListener);
        nightRenderCheckbox = new JCheckBox();
        nightRenderCheckbox.setText(resource.getString("HomeAssistantFloorPlan.Panel.nightRender.text"));
        nightRenderCheckbox.setToolTipText("<html>Add a second render pass at a different time-of-day.<br>Use this to generate a night-time floor plan for HA dark mode.</html>");
        nightRenderCheckbox.setBorder(null);
        nightRenderCheckbox.setSelected(renderingTimes.size() > 1);
        nightRenderCheckbox.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent ev) {
                nightRenderTimeSpinner.setVisible(nightRenderCheckbox.isSelected());
                renderTimeChangeListener.stateChanged(null);
            }
        });
        nightRenderTimeModel = new SpinnerDateModel();
        nightRenderTimeSpinner = new JSpinner(nightRenderTimeModel);
        final JSpinner.DateEditor nightTimeEditor = new JSpinner.DateEditor(nightRenderTimeSpinner);
        nightTimeEditor.getFormat().setTimeZone(timeZone);
        nightTimeEditor.getFormat().applyPattern("HH:mm");
        nightTimeEditor.getTextField().setHorizontalAlignment(JTextField.RIGHT);
        nightRenderTimeSpinner.setEditor(nightTimeEditor);
        final DateFormatter nightTimeFormatter = (DateFormatter)nightTimeEditor.getTextField().getFormatter();
        nightTimeFormatter.setAllowsInvalid(false);
        nightTimeFormatter.setOverwriteMode(true);
        nightRenderTimeModel.setValue(new Date(renderingTimes.get(renderingTimes.size() - 1)));
        nightRenderTimeSpinner.setVisible(nightRenderCheckbox.isSelected());
        nightRenderTimeSpinner.addChangeListener(renderTimeChangeListener);

        imageFormatLabel = new JLabel();
        imageFormatLabel.setText(resource.getString("HomeAssistantFloorPlan.Panel.imageFormatLabel.text"));
        imageFormatComboBox = new JComboBox<Controller.ImageFormat>(Controller.ImageFormat.values());
        imageFormatComboBox.setSelectedItem(controller.getImageFormat());
        imageFormatComboBox.setRenderer(new DefaultListCellRenderer() {
            public Component getListCellRendererComponent(JList<?> jList, Object o, int i, boolean b, boolean b1) {
                Component rendererComponent = super.getListCellRendererComponent(jList, o, i, b, b1);
                setText(resource.getString(String.format("HomeAssistantFloorPlan.Panel.imageFormatComboBox.%s.text", ((Controller.ImageFormat)o).name())));
                return rendererComponent;
            }
        });
        imageFormatComboBox.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent ev) {
                controller.setImageFormat((Controller.ImageFormat)imageFormatComboBox.getSelectedItem());
            }
        });

        useExistingRendersCheckbox = new JCheckBox();
        useExistingRendersCheckbox.setText(resource.getString("HomeAssistantFloorPlan.Panel.useExistingRenders.text"));
        useExistingRendersCheckbox.setToolTipText(resource.getString("HomeAssistantFloorPlan.Panel.useExistingRenders.tooltip"));
        useExistingRendersCheckbox.setSelected(controller.getUserExistingRenders());
        useExistingRendersCheckbox.addItemListener(new ItemListener() {
            public void itemStateChanged(ItemEvent ev) {
                controller.setUserExistingRenders(useExistingRendersCheckbox.isSelected());
            }
        });

        baseFolderLabel = new JLabel();
        baseFolderLabel.setText(resource.getString("HomeAssistantFloorPlan.Panel.baseFolderLabel.text"));
        baseFolderTextField = new JTextField(20);
        baseFolderTextField.setText(controller.getBaseFolder());
        baseFolderTextField.getDocument().addDocumentListener(new SimpleDocumentListener() {
            @Override
            public void executeUpdate(DocumentEvent e) {
                controller.setBaseFolder(baseFolderTextField.getText());
            }
        });

        outputDirectoryLabel = new JLabel();
        outputDirectoryLabel.setText(resource.getString("HomeAssistantFloorPlan.Panel.outputDirectoryLabel.text"));
        outputDirectoryTextField = new JTextField(20);
        outputDirectoryTextField.setText(controller.getOutputDirectory());
        outputDirectoryTextField.getDocument().addDocumentListener(new SimpleDocumentListener() {
            @Override
            public void executeUpdate(DocumentEvent e) {
                startButton.setEnabled(!outputDirectoryTextField.getText().isEmpty());
                controller.setOutputDirectory(outputDirectoryTextField.getText());
            }
        });
        outputDirectoryBrowseButton = new JButton(actionMap.get(ActionType.BROWSE));
        outputDirectoryBrowseButton.setText(resource.getString("HomeAssistantFloorPlan.Panel.browseButton.text"));
        outputDirectoryOpenButton = new JButton("Open");
        outputDirectoryOpenButton.setToolTipText("Open output directory in file manager");
        outputDirectoryOpenButton.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                String dir = controller.getEffectiveOutputDirectory();
                if (dir.isEmpty()) return;
                try {
                    java.awt.Desktop.getDesktop().open(new java.io.File(dir));
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(Panel.this,
                        "Could not open directory: " + ex.getMessage(),
                        resource.getString("HomeAssistantFloorPlan.Panel.error.title"),
                        JOptionPane.ERROR_MESSAGE);
                }
            }
        });
        outputDirectoryChooser = new FileContentManager(preferences);

        progressBar = new JProgressBar() {
            @Override
            public String getString() {
                return String.format("%d/%d", getValue(), getMaximum());
            }
        };
        progressBar.setStringPainted(true);
        progressBar.setMinimum(0);
        progressBar.setMaximum(controller.getNumberOfTotalRenders());
        controller.addPropertyChangeListener(Controller.Property.COMPLETED_RENDERS, new PropertyChangeListener() {
            public void propertyChange(PropertyChangeEvent ev) {
                progressBar.setValue(((Number)ev.getNewValue()).intValue());
            }
        });
        controller.addPropertyChangeListener(Controller.Property.NUMBER_OF_RENDERS, new PropertyChangeListener() {
            public void propertyChange(PropertyChangeEvent ev) {
                progressBar.setMaximum(controller.getNumberOfTotalRenders());
                progressBar.setValue(0);
                progressBar.repaint();
            }
        });

        startButton = new JButton(actionMap.get(ActionType.START));
        startButton.setText(resource.getString("HomeAssistantFloorPlan.Panel.startButton.text"));
        startButton.setEnabled(!outputDirectoryTextField.getText().isEmpty());
        closeButton = new JButton(actionMap.get(ActionType.CLOSE));
        closeButton.setText(resource.getString("HomeAssistantFloorPlan.Panel.closeButton.text"));
    }

    private void setComponentsEnabled(boolean enabled) {
        detectedLightsTree.setEnabled(enabled);
        otherEntitiesTree.setEnabled(enabled);
        resolutionTextField.setEnabled(enabled);
        lightMixingModeComboBox.setEnabled(enabled);
        sensitivitySpinner.setEnabled(enabled);
        rendererComboBox.setEnabled(enabled);
        qualityComboBox.setEnabled(enabled);
        renderTimeSpinner.setEnabled(enabled);
        nightRenderCheckbox.setEnabled(enabled);
        nightRenderTimeSpinner.setEnabled(enabled);
        imageFormatComboBox.setEnabled(enabled);
        baseFolderTextField.setEnabled(enabled);
        outputDirectoryTextField.setEnabled(enabled);
        outputDirectoryBrowseButton.setEnabled(enabled);
        useExistingRendersCheckbox.setEnabled(enabled);
        cameraComboBox.setEnabled(enabled);
        entityBrowser.setComponentsEnabled(enabled);
        if (enabled) {
            startButton.setAction(getActionMap().get(ActionType.START));
            startButton.setText(resource.getString("HomeAssistantFloorPlan.Panel.startButton.text"));
        } else {
            startButton.setAction(getActionMap().get(ActionType.STOP));
            startButton.setText(resource.getString("HomeAssistantFloorPlan.Panel.stopButton.text"));
        }
    }

    private void layoutComponents() {
        int labelAlignment = OperatingSystem.isMacOSX() ? JLabel.TRAILING : JLabel.LEADING;
        int standardGap = Math.round(2 * SwingTools.getResolutionScale());
        Insets insets = new Insets(0, standardGap, 0, standardGap);
        int currentGridYIndex = 0;

        /* Build-verification banner: shown only for dev/test builds (anything that isn't an
         * exact release tag, e.g. "before-device-groups-6-g9f25fa1" or a raw commit hash from
         * `git describe --always --tags`), so it's unmistakable at a glance whether a locally
         * built jar - as opposed to a proper tagged release - is the one actually loaded.
         * Hidden entirely for a clean release version (e.g. "v0.15.7"). */
        String buildVersion = resource.containsKey("version") ? resource.getString("version") : "";
        String buildTime = resource.containsKey("buildTime") ? resource.getString("buildTime") : "";
        boolean isReleaseVersion = buildVersion.matches("v?\\d+\\.\\d+\\.\\d+");
        JLabel testBanner = new JLabel(
            isReleaseVersion ? "" : ("Dev build " + buildVersion + " — built " + buildTime), JLabel.CENTER);
        testBanner.setForeground(java.awt.Color.RED);
        testBanner.setFont(testBanner.getFont().deriveFont(java.awt.Font.BOLD, 14f));
        testBanner.setVisible(!isReleaseVersion);
        add(testBanner, new GridBagConstraints(
            0, currentGridYIndex, 4, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        currentGridYIndex++;

        currentGridYIndex = entityBrowser.layoutTreeComponents(this, insets, currentGridYIndex);

        /* Camera selector */
        add(cameraLabel, new GridBagConstraints(
            0, currentGridYIndex, 1, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        add(cameraComboBox, new GridBagConstraints(
            1, currentGridYIndex, 3, 1, 1, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        currentGridYIndex++;

        /* Resolution */
        add(resolutionLabel, new GridBagConstraints(
            0, currentGridYIndex, 1, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        add(resolutionTextField, new GridBagConstraints(
            1, currentGridYIndex, 3, 1, 1, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        currentGridYIndex++;

        /* Light mixing mode + render time */
        add(EntityBrowser.labelWithHelp(this, lightMixingModeLabel,
            "<html><b>How multiple light states are combined:</b><br><br>" +
            "<b>CSS</b> &mdash; Each light is rendered separately. The browser uses CSS<br>" +
            "&nbsp;&nbsp;mix-blend-mode to combine them live. Fewest renders: O(N lights).<br>" +
            "&nbsp;&nbsp;Best performance, good for many independent lights.<br><br>" +
            "<b>Room overlay</b> &mdash; All light combinations within each room are<br>" +
            "&nbsp;&nbsp;pre-rendered as PNG overlays. Better quality per room.<br><br>" +
            "<b>Complete renders</b> &mdash; Every on/off combination of all lights is<br>" +
            "&nbsp;&nbsp;rendered. Best quality but exponential render count &mdash;<br>" +
            "&nbsp;&nbsp;only practical with very few lights.</html>"),
            new GridBagConstraints(
            0, currentGridYIndex, 1, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        add(lightMixingModeComboBox, new GridBagConstraints(
            1, currentGridYIndex, 1, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        add(EntityBrowser.labelWithHelp(this, renderTimeLabel,
            "<html><b>Simulated date &amp; time for sun position / daylight color.</b><br><br>" +
            "<b>This is NOT the render duration!</b> It controls the sun angle<br>" +
            "and natural light color used during ray tracing.<br><br>" +
            "Examples:<br>" +
            "&nbsp;&bull; Noon in summer &rarr; bright overhead daylight<br>" +
            "&nbsp;&bull; Late afternoon &rarr; warm golden shadows<br>" +
            "&nbsp;&bull; Night-time render adds a second timestamp for dark mode.</html>"),
            new GridBagConstraints(
            2, currentGridYIndex, 1, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        add(renderTimeSpinner, new GridBagConstraints(
            3, currentGridYIndex, 1, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        currentGridYIndex++;

        /* Renderer + Night render*/
        add(EntityBrowser.labelWithHelp(this, rendererLabel,
            "<html><b>Ray-tracing engine used to render each image:</b><br><br>" +
            "<b>YafaRay</b> &mdash; Modern renderer, generally faster and higher quality.<br>" +
            "&nbsp;&nbsp;Recommended for most use cases.<br><br>" +
            "<b>SunFlow</b> &mdash; The original SweetHome3D renderer. Slower,<br>" +
            "&nbsp;&nbsp;but may produce a different look.<br><br>" +
            "Render duration per image varies by machine, resolution and scene.<br>" +
            "Rough estimates (YafaRay, 1024&times;576):<br>" +
            "&nbsp;&bull; Low quality: ~30 sec &ndash; 3 min<br>" +
            "&nbsp;&bull; High quality: ~5 &ndash; 30 min</html>"),
            new GridBagConstraints(
            0, currentGridYIndex, 1, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        add(rendererComboBox, new GridBagConstraints(
            1, currentGridYIndex, 1, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        add(nightRenderCheckbox, new GridBagConstraints(
            2, currentGridYIndex, 1, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        add(nightRenderTimeSpinner, new GridBagConstraints(
            3, currentGridYIndex, 1, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        currentGridYIndex++;

        /* Image format + Quality */
        add(EntityBrowser.labelWithHelp(this, imageFormatLabel,
            "<html><b>Output image format for floor plan images:</b><br><br>" +
            "<b>PNG</b> &mdash; Lossless, supports transparency.<br>" +
            "&nbsp;&nbsp;Required for Room overlay mode. Larger file size.<br><br>" +
            "<b>JPEG</b> &mdash; Lossy compression, smaller files.<br>" +
            "&nbsp;&nbsp;Cannot be used with Room overlay (no transparency).</html>"),
            new GridBagConstraints(
            0, currentGridYIndex, 1, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        add(imageFormatComboBox, new GridBagConstraints(
            1, currentGridYIndex, 1, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        add(EntityBrowser.labelWithHelp(this, qualityLabel,
            "<html><b>Ray sampling quality per rendered image:</b><br><br>" +
            "<b>High</b> &mdash; More ray samples. Smoother shadows, less noise.<br>" +
            "&nbsp;&nbsp;Significantly slower. Use for final output.<br><br>" +
            "<b>Low</b> &mdash; Fewer samples. Faster but grainy.<br>" +
            "&nbsp;&nbsp;Good for test/preview runs.<br><br>" +
            "Typical times per image (varies by machine &amp; scene):<br>" +
            "&nbsp;&bull; Low:&nbsp;&nbsp;~30 sec &ndash; 3 min<br>" +
            "&nbsp;&bull; High: ~5 &ndash; 30 min</html>"),
            new GridBagConstraints(
            2, currentGridYIndex, 1, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        add(qualityComboBox, new GridBagConstraints(
            3, currentGridYIndex, 1, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        currentGridYIndex++;

        /* Sensitivity */
        add(EntityBrowser.labelWithHelp(this, sensitivityLabel,
            "<html><b>Pixel difference threshold for light overlay images (0&ndash;100):</b><br><br>" +
            "When computing a light overlay, pixels where the lit and unlit renders<br>" +
            "differ by more than this value are included in the overlay layer.<br><br>" +
            "&nbsp;&bull; <b>Lower</b> value &rarr; more sensitive, picks up subtle light changes<br>" +
            "&nbsp;&bull; <b>Higher</b> value &rarr; only strong brightness differences included<br><br>" +
            "Default: 10. Increase if you see unwanted ambient bleed in overlays.</html>"),
            new GridBagConstraints(
            0, currentGridYIndex, 1, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        add(sensitivitySpinner, new GridBagConstraints(
            1, currentGridYIndex, 1, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        currentGridYIndex++;

        /* Base folder */
        add(baseFolderLabel, new GridBagConstraints(
            0, currentGridYIndex, 1, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        add(baseFolderTextField, new GridBagConstraints(
            1, currentGridYIndex, 2, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        currentGridYIndex++;

        /* Output directory */
        JPanel outputDirLabelPanel = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 2, 0));
        outputDirLabelPanel.add(outputDirectoryLabel);
        outputDirLabelPanel.add(EntityBrowser.createHelpButton(this, "<html>Local folder where rendered images and the floor plan YAML will be saved.<br><br>" +
            "If a camera name is set, a subfolder with that name is created automatically.<br>" +
            "The output structure is:<br>" +
            "<tt>&nbsp;&nbsp;&lt;output dir&gt;/&lt;camera&gt;/renders/</tt><br>" +
            "<tt>&nbsp;&nbsp;&lt;output dir&gt;/&lt;camera&gt;/floorplan/</tt></html>"));
        add(outputDirLabelPanel, new GridBagConstraints(
            0, currentGridYIndex, 1, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        add(outputDirectoryTextField, new GridBagConstraints(
            1, currentGridYIndex, 2, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        JPanel outputDirButtonPanel = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 2, 0));
        outputDirButtonPanel.add(outputDirectoryBrowseButton);
        outputDirButtonPanel.add(outputDirectoryOpenButton);
        add(outputDirButtonPanel, new GridBagConstraints(
            3, currentGridYIndex, 1, 1, 0, 0, GridBagConstraints.LINE_START,
            GridBagConstraints.NONE, insets, 0, 0));
        currentGridYIndex++;

        /* Base folder */
        add(EntityBrowser.labelWithHelp(this, baseFolderLabel,
            "<html><b>Home Assistant www folder path prefix for generated YAML image URLs.</b><br><br>" +
            "Set this to the path (relative to HA <tt>www/</tt>) where you copy the output files.<br><br>" +
            "Example: if you copy to <tt>config/www/floorplan/</tt>, set this to <tt>floorplan</tt><br>" +
            "→ YAML image paths will be <tt>/local/floorplan/&lt;camera&gt;/floorplan/...</tt><br><br>" +
            "Leave empty to use paths starting directly at <tt>/local/</tt>.</html>"),
            new GridBagConstraints(
            0, currentGridYIndex, 1, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        add(baseFolderTextField, new GridBagConstraints(
            1, currentGridYIndex, 2, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        currentGridYIndex++;

        currentGridYIndex = entityBrowser.layoutHaConnectionComponents(this, insets, currentGridYIndex);

        /* Options */
        add(useExistingRendersCheckbox, new GridBagConstraints(
            0, currentGridYIndex, 2, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        currentGridYIndex++;

        /* Progress bar */
        add(progressBar, new GridBagConstraints(
            0, currentGridYIndex, 4, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
    }

    public void displayView(View parentView) {
        if (controller.isProjectEmpty()) {
            JOptionPane.showMessageDialog(null, resource.getString("HomeAssistantFloorPlan.Panel.error.emptyProject.text"),
                resource.getString("HomeAssistantFloorPlan.Panel.error.title"), JOptionPane.ERROR_MESSAGE);
            return;
        }
        if (currentPanel == this) {
            SwingUtilities.getWindowAncestor(Panel.this).toFront();
            return;
        }
        if (currentPanel != null)
            currentPanel.close();
        entityBrowser.verifyHaConnectionAsync();
        final JOptionPane optionPane = new JOptionPane(this,
                JOptionPane.PLAIN_MESSAGE, JOptionPane.OK_CANCEL_OPTION,
                null, new Object [] {startButton, entityBrowser.getCheckEntitiesButton(), closeButton}, startButton);
        final JDialog dialog =
        optionPane.createDialog(SwingUtilities.getRootPane((Component)parentView), resource.getString("HomeAssistantFloorPlan.Plugin.NAME"));
        dialog.applyComponentOrientation(parentView != null ?
            ((JComponent)parentView).getComponentOrientation() : ComponentOrientation.getOrientation(Locale.getDefault()));
        dialog.setModal(false);
        dialog.setResizable(true);
        dialog.pack();
        dialog.setSize(700, 800);

        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent ev) {
                currentPanel = null;
            }
            @Override
            public void windowClosing(WindowEvent ev) {
                stop();
            }
        });

        dialog.setVisible(true);
        currentPanel = this;
    }

    private void buildEntitiesGroupsTree(JTree tree, Map<String, List<Entity>> entityGroups) {
        DefaultTreeModel model = (DefaultTreeModel)tree.getModel();
        DefaultMutableTreeNode root = (DefaultMutableTreeNode)model.getRoot();

        root.removeAllChildren();
        model.reload();

        for (String group : new TreeSet<String>(entityGroups.keySet())) {
            DefaultMutableTreeNode groupNode;
            if (entityGroups.get(group).size() != 1 || entityGroups.get(group).get(0).getName() != group)
            {
                groupNode = new DefaultMutableTreeNode(group);
                for (Entity light : new TreeSet<>(entityGroups.get(group)))
                    groupNode.add(new DefaultMutableTreeNode(new EntityNode(light)));
            }
            else
                groupNode = new DefaultMutableTreeNode(new EntityNode(entityGroups.get(group).get(0)));
            model.insertNodeInto(groupNode, root, root.getChildCount());
        }

        for (int i = 0; i < tree.getRowCount(); i++) {
            tree.expandRow(i);
        }
    }

    private void applyResolution() {
        Matcher m = Pattern.compile("(\\d+)\\s*[xX\u00d7]\\s*(\\d+)").matcher(resolutionTextField.getText().trim());
        if (m.find()) {
            int w = Integer.parseInt(m.group(1));
            int h = Integer.parseInt(m.group(2));
            if (w >= 10 && h >= 10 && w <= 10000 && h <= 10000) {
                controller.setRenderWidth(w);
                controller.setRenderHeight(h);
                resolutionTextField.setText(w + " x " + h);
                return;
            }
        }
        resolutionTextField.setText(controller.getRenderWidth() + " x " + controller.getRenderHeight());
    }

    private java.awt.image.BufferedImage scaleImage(java.awt.image.BufferedImage src, int maxW, int maxH) {
        if (maxW <= 0 || maxH <= 0) return src;
        double scale = Math.min((double)maxW / src.getWidth(), (double)maxH / src.getHeight());
        int w = Math.max(1, (int)(src.getWidth() * scale));
        int h = Math.max(1, (int)(src.getHeight() * scale));
        java.awt.image.BufferedImage out = new java.awt.image.BufferedImage(w, h, src.getType());
        out.createGraphics().drawImage(src.getScaledInstance(w, h, java.awt.Image.SCALE_FAST), 0, 0, null);
        return out;
    }

    private void openEntityOptionsPanel(Entity entity) {
        EntityOptionsPanel entityOptionsPanel = new EntityOptionsPanel(preferences, entity, controller);
        entityOptionsPanel.displayView(this);
    }

    private JDialog showRenderProgressWindow() {
        JDialog win = new JDialog(SwingUtilities.getWindowAncestor(this),
            resource.getString("HomeAssistantFloorPlan.Plugin.NAME") + " — Rendering",
            java.awt.Dialog.ModalityType.MODELESS);
        win.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);

        JLabel previewLabel = new JLabel("Waiting for first render...", JLabel.CENTER);
        previewLabel.setPreferredSize(new java.awt.Dimension(480, 270));
        previewLabel.setBorder(LineBorder.createGrayLineBorder());

        /* Makes the automatic re-render detection visible: otherwise a run that silently
         * reuses existing images (because nothing render-affecting changed) looks identical
         * to one that doesn't, from the user's point of view. */
        JLabel rerenderStatusLabel = new JLabel(
            controller.hasRenderAffectingChanges()
                ? "Re-rendering images (camera, lights, resolution, or visibility conditions changed)"
                : "Reusing existing renders (nothing render-affecting changed since last run)",
            JLabel.CENTER);
        rerenderStatusLabel.setFont(rerenderStatusLabel.getFont().deriveFont(java.awt.Font.ITALIC));

        JProgressBar winProgress = new JProgressBar() {
            @Override
            public String getString() {
                return String.format("%d / %d", getValue(), getMaximum());
            }
        };
        winProgress.setStringPainted(true);
        winProgress.setMinimum(0);
        winProgress.setMaximum(controller.getNumberOfTotalRenders());
        controller.addPropertyChangeListener(Controller.Property.COMPLETED_RENDERS, new PropertyChangeListener() {
            public void propertyChange(PropertyChangeEvent ev) {
                EventQueue.invokeLater(() -> winProgress.setValue(((Number)ev.getNewValue()).intValue()));
            }
        });
        controller.addPropertyChangeListener(Controller.Property.RENDER_PREVIEW, new PropertyChangeListener() {
            public void propertyChange(PropertyChangeEvent ev) {
                java.awt.image.BufferedImage img = (java.awt.image.BufferedImage) ev.getNewValue();
                if (img != null) {
                    java.awt.image.BufferedImage scaled = scaleImage(img,
                        previewLabel.getWidth() > 0 ? previewLabel.getWidth() : 480,
                        previewLabel.getHeight() > 0 ? previewLabel.getHeight() : 270);
                    EventQueue.invokeLater(() -> previewLabel.setIcon(new javax.swing.ImageIcon(scaled)));
                }
            }
        });

        JLabel timerLabel = new JLabel("00:00", JLabel.RIGHT);
        timerLabel.setFont(timerLabel.getFont().deriveFont(java.awt.Font.BOLD));
        javax.swing.Timer swingTimer = new javax.swing.Timer(1000, null);
        swingTimer.addActionListener(e -> {
            long elapsed = (System.currentTimeMillis() - renderStartTime) / 1000;
            timerLabel.setText(String.format("%02d:%02d", elapsed / 60, elapsed % 60));
        });
        swingTimer.start();
        win.addWindowListener(new java.awt.event.WindowAdapter() {
            public void windowClosed(java.awt.event.WindowEvent e) { swingTimer.stop(); }
        });

        JButton stopButton = new JButton(resource.getString("HomeAssistantFloorPlan.Panel.stopButton.text"));
        stopButton.addActionListener(e -> stop());

        JPanel progressRow = new JPanel(new BorderLayout(6, 0));
        progressRow.add(winProgress, BorderLayout.CENTER);
        progressRow.add(timerLabel, BorderLayout.EAST);

        JPanel south = new JPanel(new BorderLayout(4, 4));
        south.add(progressRow, BorderLayout.CENTER);
        south.add(stopButton, BorderLayout.EAST);

        win.getContentPane().setLayout(new BorderLayout(0, 4));
        win.getContentPane().add(rerenderStatusLabel, BorderLayout.NORTH);
        win.getContentPane().add(previewLabel, BorderLayout.CENTER);
        win.getContentPane().add(south, BorderLayout.SOUTH);
        win.pack();
        win.setLocationRelativeTo(SwingUtilities.getWindowAncestor(this));
        win.setVisible(true);
        return win;
    }

    private void stop() {
        if (renderExecutor != null)
            renderExecutor.shutdownNow();
        controller.stop();
    }

    private void close() {
        Window window = SwingUtilities.getWindowAncestor(this);
        if (window.isDisplayable())
            window.dispose();
    }
};
