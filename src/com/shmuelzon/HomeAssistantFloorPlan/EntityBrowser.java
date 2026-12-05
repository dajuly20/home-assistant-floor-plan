package com.shmuelzon.HomeAssistantFloorPlan;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.GridBagConstraints;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.JTree;
import javax.swing.border.LineBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.TreeExpansionEvent;
import javax.swing.event.TreeExpansionListener;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeCellRenderer;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;

/**
 * Fork feature "EntityBrowser": the entity picker UI around the plugin's main panel.
 *
 * - Left tree: all detected SH3D entities grouped by domain, colored by whether they exist in HA,
 *   context menu (copy, rename, "did you mean?", options), search field
 * - Right tree: SH3D entities + remaining HA entities, context menu (copy, rename, open in HA, options),
 *   search field
 * - Accordion mode + collapse-all buttons for both trees
 * - "Select entities" scrollable dialog with domain filter and search
 * - Home Assistant connection rows (URL, token, login, token status, fetch / select entities buttons),
 *   which drive HaApiClient
 * - Small "?" help buttons next to labels (labelWithHelp / createHelpButton)
 *
 * Panel only creates one instance and calls the create/layout/enable hooks, so upstream changes
 * to Panel.java don't collide with the fork's UI code.
 */
public class EntityBrowser {
    private final JComponent owner;
    private final Controller controller;
    private final ResourceBundle resource;
    private final Consumer<Entity> openEntityOptions;

    private JLabel detectedLightsLabel;
    private JTree detectedLightsTree;
    private JTextField sh3dSearchField;
    private JLabel otherEntitiesLabel;
    private JTree otherEntitiesTree;
    private JTextField haSearchField;
    private JLabel haUrlLabel;
    private JComboBox<String> haUrlProtocolComboBox;
    private JTextField haUrlTextField;
    private JLabel haApiTokenLabel;
    private JPasswordField haApiTokenTextField;
    private JLabel haEntityCountLabel;
    private JLabel haLastFetchedLabel;
    private JButton haLoginButton;
    private JLabel haTokenStatusLabel;
    private JButton fetchEntitiesButton;
    private JButton showEntitiesButton;
    private JButton checkEntitiesButton;
    private JCheckBox sh3dAccordionCheckbox;
    private JCheckBox haAccordionCheckbox;
    private JButton sh3dCollapseButton;
    private JButton haCollapseButton;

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

    /* owner is the plugin's main Panel: parent of every dialog and target of the layout hooks.
     * openEntityOptions opens the per-entity options dialog (Panel.openEntityOptionsPanel). */
    public EntityBrowser(JComponent owner, Controller controller, ResourceBundle resource, Consumer<Entity> openEntityOptions) {
        this.owner = owner;
        this.controller = controller;
        this.resource = resource;
        this.openEntityOptions = openEntityOptions;
        createComponents();
    }

    public JLabel getDetectedLightsLabel() {
        return detectedLightsLabel;
    }

    public JTree getDetectedLightsTree() {
        return detectedLightsTree;
    }

    public JLabel getOtherEntitiesLabel() {
        return otherEntitiesLabel;
    }

    public JTree getOtherEntitiesTree() {
        return otherEntitiesTree;
    }

    public JButton getCheckEntitiesButton() {
        return checkEntitiesButton;
    }

    private void createComponents() {
        detectedLightsLabel = new JLabel(resource.getString("HomeAssistantFloorPlan.EntityBrowser.detectedTreeLabel.text"));
        detectedLightsTree = createTree(resource.getString("HomeAssistantFloorPlan.EntityBrowser.detectedTree.root.text"));
        {
            List<Entity> allEntities = new ArrayList<>(controller.getLightEntities());
            allEntities.addAll(controller.getOtherEntities());
            buildEntitiesGroupsTree(detectedLightsTree, allEntities.stream()
                .collect(Collectors.groupingBy(e -> e.getName().split("\\.")[0])));
        }

        sh3dSearchField = createSearchField("Enter search term", () -> refreshTrees());

        otherEntitiesLabel = new JLabel(resource.getString("HomeAssistantFloorPlan.EntityBrowser.haTreeLabel.text"));
        otherEntitiesTree = createTree(resource.getString("HomeAssistantFloorPlan.EntityBrowser.haTree.root.text"));
        buildEntitiesGroupsTree(otherEntitiesTree, new java.util.HashMap<>());
        otherEntitiesTree.addMouseListener(new java.awt.event.MouseAdapter() {
            private void handleEvent(java.awt.event.MouseEvent event) {
                TreePath path = otherEntitiesTree.getPathForLocation(event.getX(), event.getY());
                if (path == null) return;
                DefaultMutableTreeNode node = (DefaultMutableTreeNode) path.getLastPathComponent();
                if (!node.isLeaf()) return;
                Object userObj = node.getUserObject();
                String entityId = (userObj instanceof HaEntityNode)
                    ? ((HaEntityNode) userObj).entityId : userObj.toString();

                if (!event.isPopupTrigger()) {
                    if (event.getClickCount() == 2 && otherEntitiesTree.isEnabled()) {
                        Entity entity = findEntityByName(entityId);
                        if (entity != null) openEntityOptions.accept(entity);
                    }
                    return;
                }
                otherEntitiesTree.setSelectionPath(path);
                JPopupMenu menu = new JPopupMenu();
                JMenuItem copyItem = new JMenuItem("Copy to clipboard");
                copyItem.addActionListener(e -> copyToClipboard(entityId));
                menu.add(copyItem);

                Entity backingEntity = findEntityByName(entityId);
                if (backingEntity != null) {
                    JMenuItem renameItem = new JMenuItem("Rename...");
                    renameItem.addActionListener(e -> renameEntity(otherEntitiesTree, backingEntity));
                    menu.add(renameItem);
                }

                JMenuItem openItem = new JMenuItem("Open in Home Assistant");
                openItem.addActionListener(e -> openEntityInHomeAssistant(entityId));
                menu.add(openItem);

                if (backingEntity != null) {
                    JMenuItem optionsItem = new JMenuItem("Options...");
                    optionsItem.addActionListener(e -> openEntityOptions.accept(backingEntity));
                    menu.add(optionsItem);
                }

                menu.show(otherEntitiesTree, event.getX(), event.getY());
            }
            public void mousePressed(java.awt.event.MouseEvent event) { handleEvent(event); }
            public void mouseReleased(java.awt.event.MouseEvent event) { handleEvent(event); }
        });
        otherEntitiesTree.setCellRenderer(new DefaultTreeCellRenderer() {
            {
                // Use empty icon instead of null to avoid NullPointerException in newer Java versions
                javax.swing.Icon emptyIcon = new javax.swing.Icon() {
                    public void paintIcon(java.awt.Component c, java.awt.Graphics g, int x, int y) {}
                    public int getIconWidth() { return 0; }
                    public int getIconHeight() { return 0; }
                };
                setLeafIcon(emptyIcon);
                setOpenIcon(emptyIcon);
                setClosedIcon(emptyIcon);
            }
            @Override
            public Component getTreeCellRendererComponent(JTree t, Object value, boolean sel, boolean expanded, boolean leaf, int row, boolean hasFocus) {
                super.getTreeCellRendererComponent(t, value, sel, expanded, leaf, row, hasFocus);
                if (leaf && value instanceof DefaultMutableTreeNode) {
                    Object userObj = ((DefaultMutableTreeNode) value).getUserObject();
                    if (userObj instanceof HaEntityNode && !sel) {
                        setForeground(((HaEntityNode) userObj).matched
                            ? new java.awt.Color(0, 140, 0)
                            : new java.awt.Color(200, 100, 0));
                    }
                }
                return this;
            }
        });

        haSearchField = createSearchField("Enter search term", () -> checkEntities());

        PropertyChangeListener updateTreeOnProperyChanged = new PropertyChangeListener() {
            public void propertyChange(PropertyChangeEvent ev) {
                refreshTrees();
            }
        };
        controller.addPropertyChangeListener(Controller.Property.NUMBER_OF_RENDERS, updateTreeOnProperyChanged);
        for (Entity light : controller.getLightEntities()) {
            light.addPropertyChangeListener(Entity.Property.ALWAYS_ON, updateTreeOnProperyChanged);
            light.addPropertyChangeListener(Entity.Property.IS_RGB, updateTreeOnProperyChanged);
            light.addPropertyChangeListener(Entity.Property.DISPLAY_FURNITURE_CONDITION, updateTreeOnProperyChanged);
        }

        // Populate right tree immediately if cached entities exist
        if (!controller.getHaApiClient().getCachedHaEntityIds().isEmpty())
            checkEntities();

        checkEntitiesButton = new JButton("Check entities");
        checkEntitiesButton.addActionListener(e -> checkEntities());

        sh3dAccordionCheckbox = new JCheckBox("Accordion Mode", true);
        haAccordionCheckbox = new JCheckBox("Accordion Mode", true);
        sh3dCollapseButton = new JButton("-");
        sh3dCollapseButton.setToolTipText("Collapse all");
        sh3dCollapseButton.setFont(sh3dCollapseButton.getFont().deriveFont(java.awt.Font.BOLD, 10f));
        sh3dCollapseButton.setMargin(new java.awt.Insets(0, 4, 0, 4));
        haCollapseButton = new JButton("-");
        haCollapseButton.setToolTipText("Collapse all");
        haCollapseButton.setFont(haCollapseButton.getFont().deriveFont(java.awt.Font.BOLD, 10f));
        haCollapseButton.setMargin(new java.awt.Insets(0, 4, 0, 4));

        detectedLightsTree.addTreeExpansionListener(new TreeExpansionListener() {
            public void treeExpanded(TreeExpansionEvent e) {
                if (!sh3dAccordionCheckbox.isSelected()) return;
                collapseOtherDomains(detectedLightsTree, e.getPath());
            }
            public void treeCollapsed(TreeExpansionEvent e) {}
        });
        otherEntitiesTree.addTreeExpansionListener(new TreeExpansionListener() {
            public void treeExpanded(TreeExpansionEvent e) {
                if (!haAccordionCheckbox.isSelected()) return;
                collapseOtherDomains(otherEntitiesTree, e.getPath());
            }
            public void treeCollapsed(TreeExpansionEvent e) {}
        });

        sh3dAccordionCheckbox.addActionListener(e -> {
            if (sh3dAccordionCheckbox.isSelected()) expandFirstDomain(detectedLightsTree);
        });
        haAccordionCheckbox.addActionListener(e -> {
            if (haAccordionCheckbox.isSelected()) expandFirstDomain(otherEntitiesTree);
        });

        sh3dCollapseButton.addActionListener(e -> collapseAllDomains(detectedLightsTree));
        haCollapseButton.addActionListener(e -> collapseAllDomains(otherEntitiesTree));

        haUrlLabel = new JLabel();
        haUrlLabel.setText(resource.getString("HomeAssistantFloorPlan.Panel.haUrlLabel.text"));
        haUrlProtocolComboBox = new JComboBox<>(new String[]{"https://", "http://"});
        haUrlProtocolComboBox.setPrototypeDisplayValue("https://");
        String savedUrl = controller.getHaApiClient().getHaUrl();
        String savedProtocol = savedUrl.startsWith("http://") ? "http://" : "https://";
        String savedHost = savedUrl.replaceFirst("^https?://", "");
        haUrlProtocolComboBox.setSelectedItem(savedProtocol);
        haUrlTextField = new JTextField(20);
        haUrlTextField.setText(savedHost);
        SimpleDocumentListener haUrlListener = new SimpleDocumentListener() {
            @Override
            public void executeUpdate(DocumentEvent e) {
                controller.getHaApiClient().setHaUrl((String)haUrlProtocolComboBox.getSelectedItem() + haUrlTextField.getText());
            }
        };
        haUrlTextField.getDocument().addDocumentListener(haUrlListener);
        haUrlProtocolComboBox.addActionListener(e ->
            controller.getHaApiClient().setHaUrl((String)haUrlProtocolComboBox.getSelectedItem() + haUrlTextField.getText()));

        haApiTokenLabel = new JLabel();
        haApiTokenLabel.setText(resource.getString("HomeAssistantFloorPlan.Panel.haApiTokenLabel.text"));
        haApiTokenTextField = new JPasswordField(20);
        haApiTokenTextField.setText(controller.getHaApiClient().getHaApiToken());
        haApiTokenTextField.setToolTipText("Paste a Home Assistant Long-Lived Access Token here instead of using Login to HA");
        haApiTokenTextField.getDocument().addDocumentListener(new SimpleDocumentListener() {
            @Override
            public void executeUpdate(DocumentEvent e) {
                controller.getHaApiClient().setHaApiToken(new String(haApiTokenTextField.getPassword()).trim());
                updateTokenStatusLabel();
            }
        });

        haLoginButton = new JButton();
        haLoginButton.setText(resource.getString("HomeAssistantFloorPlan.Panel.haLoginButton.text"));
        haLoginButton.setToolTipText(resource.getString("HomeAssistantFloorPlan.Panel.haLoginButton.tooltip"));
        haLoginButton.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                haLoginButton.setEnabled(false);
                haLoginButton.setText(resource.getString("HomeAssistantFloorPlan.Panel.haLoginButton.waiting.text"));
                try {
                    controller.getHaApiClient().startOAuthFlow(new HaApiClient.OAuthCallback() {
                        public void onSuccess(String accessToken) {
                            EventQueue.invokeLater(() -> {
                                haLoginButton.setEnabled(true);
                                haLoginButton.setText(resource.getString("HomeAssistantFloorPlan.Panel.haLoginButton.text"));
                                updateTokenStatusLabel();
                                triggerFetchEntities(true);
                            });
                        }
                        public void onError(String message) {
                            EventQueue.invokeLater(() -> {
                                haLoginButton.setEnabled(true);
                                haLoginButton.setText(resource.getString("HomeAssistantFloorPlan.Panel.haLoginButton.text"));
                                JOptionPane.showMessageDialog(owner,
                                    resource.getString("HomeAssistantFloorPlan.Panel.error.oauthFailed.text") + "\n" + message,
                                    resource.getString("HomeAssistantFloorPlan.Panel.error.title"),
                                    JOptionPane.ERROR_MESSAGE);
                            });
                        }
                    });
                } catch (Exception ex2) {
                    haLoginButton.setEnabled(true);
                    haLoginButton.setText(resource.getString("HomeAssistantFloorPlan.Panel.haLoginButton.text"));
                    if ("HTTPS_TOKEN_REQUIRED".equals(ex2.getMessage())) {
                        JOptionPane.showMessageDialog(owner,
                            "<html>Your HA uses HTTPS — OAuth with localhost redirect is not supported.<br><br>" +
                            "The HA security page has been opened in your browser.<br>" +
                            "Scroll down to <b>Long-Lived Access Tokens</b>, create one,<br>" +
                            "and paste it into the <b>HA API Token</b> field.</html>",
                            "Login to Home Assistant",
                            JOptionPane.INFORMATION_MESSAGE);
                    } else {
                        JOptionPane.showMessageDialog(owner,
                            resource.getString("HomeAssistantFloorPlan.Panel.error.oauthFailed.text") + "\n" + ex2.getMessage(),
                            resource.getString("HomeAssistantFloorPlan.Panel.error.title"),
                            JOptionPane.ERROR_MESSAGE);
                    }
                }
            }
        });

        haTokenStatusLabel = new JLabel();
        updateTokenStatusLabel();

        fetchEntitiesButton = new JButton();
        fetchEntitiesButton.setText(resource.getString("HomeAssistantFloorPlan.Panel.fetchEntitiesButton.text"));
        fetchEntitiesButton.addActionListener(e -> triggerFetchEntities(true));

        showEntitiesButton = new JButton("Select entities");
        java.util.List<String> cached = controller.getHaApiClient().getCachedHaEntityIds();
        showEntitiesButton.setEnabled(!cached.isEmpty());
        showEntitiesButton.addActionListener(e -> showEntitiesList(controller.getHaApiClient().getCachedHaEntityIds()));

        haEntityCountLabel = new JLabel(cached.isEmpty() ? "" : cached.size() + " entities");
        haEntityCountLabel.setForeground(java.awt.Color.GRAY);
        haLastFetchedLabel = new JLabel();
        haLastFetchedLabel.setForeground(java.awt.Color.GRAY);
        updateLastFetchedLabel();
    }

    /* Hook for Panel.setComponentsEnabled() - the trees themselves are handled there. */
    public void setComponentsEnabled(boolean enabled) {
        sh3dCollapseButton.setEnabled(enabled);
        haCollapseButton.setEnabled(enabled);
    }

    /* Hook for Panel.layoutComponents(): tree captions with collapse buttons, both trees,
     * search fields and accordion checkboxes. Returns the next free grid row. */
    public int layoutTreeComponents(JPanel panel, Insets insets, int currentGridYIndex) {
        /* Detected entities captions with collapse buttons */
        JPanel sh3dLabelRow = new JPanel(new BorderLayout(4, 0));
        sh3dLabelRow.add(detectedLightsLabel, BorderLayout.CENTER);
        sh3dLabelRow.add(sh3dCollapseButton, BorderLayout.EAST);
        panel.add(sh3dLabelRow, new GridBagConstraints(
            0, currentGridYIndex, 2, 1, 1, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        JPanel haLabelRow = new JPanel(new BorderLayout(4, 0));
        haLabelRow.add(otherEntitiesLabel, BorderLayout.CENTER);
        haLabelRow.add(haCollapseButton, BorderLayout.EAST);
        panel.add(haLabelRow, new GridBagConstraints(
            2, currentGridYIndex, 2, 1, 1, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        currentGridYIndex++;

        /* Detected entities trees */
        JScrollPane detectedLightsScrollPane = new JScrollPane(detectedLightsTree);
        detectedLightsScrollPane.setPreferredSize(new Dimension(275, 350));
        panel.add(detectedLightsScrollPane, new GridBagConstraints(
            0, currentGridYIndex, 2, 1, 1, 1, GridBagConstraints.CENTER,
            GridBagConstraints.BOTH, insets, 0, 0));
        JScrollPane otherEntitiesScrollPane = new JScrollPane(otherEntitiesTree);
        otherEntitiesScrollPane.setPreferredSize(new Dimension(275, 350));
        panel.add(otherEntitiesScrollPane, new GridBagConstraints(
            2, currentGridYIndex, 2, 1, 1, 1, GridBagConstraints.CENTER,
            GridBagConstraints.BOTH, insets, 0, 0));
        currentGridYIndex++;

        /* Search fields under both trees */
        panel.add(wrapWithClearButton(sh3dSearchField), new GridBagConstraints(
            0, currentGridYIndex, 2, 1, 1, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        panel.add(wrapWithClearButton(haSearchField), new GridBagConstraints(
            2, currentGridYIndex, 2, 1, 1, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        currentGridYIndex++;

        /* Accordion mode checkboxes */
        panel.add(sh3dAccordionCheckbox, new GridBagConstraints(
            0, currentGridYIndex, 2, 1, 0, 0, GridBagConstraints.WEST,
            GridBagConstraints.NONE, insets, 0, 0));
        panel.add(haAccordionCheckbox, new GridBagConstraints(
            2, currentGridYIndex, 2, 1, 0, 0, GridBagConstraints.WEST,
            GridBagConstraints.NONE, insets, 0, 0));
        currentGridYIndex++;
        return currentGridYIndex;
    }

    /* Hook for Panel.layoutComponents(): Home Assistant connection rows. Returns the next free grid row. */
    public int layoutHaConnectionComponents(JPanel panel, Insets insets, int currentGridYIndex) {
        /* Home Assistant connection */
        JPanel haUrlPanel = new JPanel(new BorderLayout(0, 0));
        haUrlPanel.add(haUrlProtocolComboBox, BorderLayout.WEST);
        haUrlPanel.add(haUrlTextField, BorderLayout.CENTER);
        JPanel haUrlLabelPanel = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 2, 0));
        haUrlLabelPanel.add(haUrlLabel);
        haUrlLabelPanel.add(createHelpButton(owner, "<html>The URL of your Home Assistant instance.<br><br>" +
            "Examples:<br>" +
            "<tt>&nbsp;&nbsp;http://homeassistant.local:8123</tt><br>" +
            "<tt>&nbsp;&nbsp;https://myhome.duckdns.org</tt><br><br>" +
            "If you use <b>HTTPS</b>: OAuth login is not supported.<br>" +
            "Create a Long-Lived Access Token in your HA profile<br>" +
            "and paste it into the HA API Token field.</html>"));
        panel.add(haUrlLabelPanel, new GridBagConstraints(
            0, currentGridYIndex, 1, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        panel.add(haUrlPanel, new GridBagConstraints(
            1, currentGridYIndex, 2, 1, 1, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        panel.add(haLoginButton, new GridBagConstraints(
            3, currentGridYIndex, 1, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        currentGridYIndex++;

        panel.add(haApiTokenLabel, new GridBagConstraints(
            0, currentGridYIndex, 1, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        panel.add(haApiTokenTextField, new GridBagConstraints(
            1, currentGridYIndex, 2, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        currentGridYIndex++;

        panel.add(haTokenStatusLabel, new GridBagConstraints(
            0, currentGridYIndex, 1, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        panel.add(fetchEntitiesButton, new GridBagConstraints(
            1, currentGridYIndex, 2, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        panel.add(showEntitiesButton, new GridBagConstraints(
            3, currentGridYIndex, 1, 1, 0, 0, GridBagConstraints.CENTER,
            GridBagConstraints.HORIZONTAL, insets, 0, 0));
        currentGridYIndex++;

        panel.add(haEntityCountLabel, new GridBagConstraints(
            1, currentGridYIndex, 1, 1, 0, 0, GridBagConstraints.WEST,
            GridBagConstraints.NONE, insets, 0, 0));
        panel.add(haLastFetchedLabel, new GridBagConstraints(
            2, currentGridYIndex, 2, 1, 0, 0, GridBagConstraints.WEST,
            GridBagConstraints.NONE, insets, 0, 0));
        currentGridYIndex++;
        return currentGridYIndex;
    }

    private JTree createTree(String rootName) {
        final JTree tree = new JTree(new DefaultMutableTreeNode(rootName)) {
        };
        tree.addMouseListener(new java.awt.event.MouseAdapter() {
            private void handleEvent(java.awt.event.MouseEvent event) {
                TreePath path = tree.getPathForLocation(event.getX(), event.getY());
                if (path == null) return;
                DefaultMutableTreeNode node = (DefaultMutableTreeNode)path.getLastPathComponent();
                if (!node.isLeaf()) return;
                if (!(node.getUserObject() instanceof EntityNode)) return;
                EntityNode entityNode = (EntityNode)node.getUserObject();

                if (event.isPopupTrigger()) {
                    tree.setSelectionPath(path);
                    JPopupMenu menu = new JPopupMenu();
                    JMenuItem copyItem = new JMenuItem("Copy to clipboard");
                    copyItem.addActionListener(e -> copyToClipboard(entityNode.entity.getName()));
                    menu.add(copyItem);
                    menu.addSeparator();
                    JMenuItem renameItem = new JMenuItem("Rename...");
                    renameItem.addActionListener(e -> controller.openFurnitureProperties(entityNode.entity));
                    JMenuItem optionsItem = new JMenuItem("Options...");
                    optionsItem.addActionListener(e -> openEntityOptions.accept(entityNode.entity));
                    menu.add(renameItem);

                    java.util.List<String> haIds = controller.getHaApiClient().getCachedHaEntityIds();
                    if (!haIds.isEmpty() && !haIds.contains(entityNode.entity.getName())) {
                        java.util.List<String> suggestions = controller.getHaApiClient().findSimilarEntities(entityNode.entity.getName(), 3);
                        if (!suggestions.isEmpty()) {
                            JMenu suggestMenu = new JMenu("Did you mean?");
                            for (String suggestion : suggestions) {
                                JMenuItem item = new JMenuItem(suggestion);
                                item.addActionListener(e -> confirmAndRename(tree, path, entityNode.entity, suggestion));
                                suggestMenu.add(item);
                            }
                            menu.add(suggestMenu);
                        }
                    }

                    menu.add(optionsItem);
                    menu.show(tree, event.getX(), event.getY());
                } else if (event.getClickCount() == 2 && tree.isEnabled()) {
                    openEntityOptions.accept(entityNode.entity);
                }
            }
            public void mousePressed(java.awt.event.MouseEvent event) { handleEvent(event); }
            public void mouseReleased(java.awt.event.MouseEvent event) { handleEvent(event); }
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
        tree.setCellRenderer(new DefaultTreeCellRenderer() {
            {
                // Use empty icon instead of null to avoid NullPointerException in newer Java versions
                javax.swing.Icon emptyIcon = new javax.swing.Icon() {
                    public void paintIcon(java.awt.Component c, java.awt.Graphics g, int x, int y) {}
                    public int getIconWidth() { return 0; }
                    public int getIconHeight() { return 0; }
                };
                setLeafIcon(emptyIcon);
                setOpenIcon(emptyIcon);
                setClosedIcon(emptyIcon);
            }
            @Override
            public Component getTreeCellRendererComponent(JTree t, Object value, boolean sel, boolean expanded, boolean leaf, int row, boolean hasFocus) {
                super.getTreeCellRendererComponent(t, value, sel, expanded, leaf, row, hasFocus);
                if (leaf && value instanceof DefaultMutableTreeNode) {
                    Object userObj = ((DefaultMutableTreeNode) value).getUserObject();
                    if (userObj instanceof EntityNode) {
                        java.util.List<String> haIds = controller.getHaApiClient().getCachedHaEntityIds();
                        if (!haIds.isEmpty()) {
                            String entityName = ((EntityNode) userObj).entity.getName();
                            setForeground(haIds.contains(entityName)
                                ? new java.awt.Color(0, 140, 0)
                                : new java.awt.Color(200, 100, 0));
                        }
                    }
                }
                return this;
            }
        });
        tree.setBorder(LineBorder.createGrayLineBorder());
        tree.setVisibleRowCount(20);

        return tree;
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

        boolean accordion = (tree == detectedLightsTree)
            ? (sh3dAccordionCheckbox != null && sh3dAccordionCheckbox.isSelected())
            : (haAccordionCheckbox != null && haAccordionCheckbox.isSelected());
        if (accordion) {
            expandFirstDomain(tree);
        } else {
            for (int i = 0; i < tree.getRowCount(); i++)
                tree.expandRow(i);
        }
    }

    private void confirmAndRename(JTree tree, TreePath path, Entity entity, String suggestion) {
        JTextField field = new JTextField(suggestion, 40);
        JButton applyButton = new JButton("Apply");
        JPanel panel = new JPanel(new BorderLayout(4, 0));
        panel.add(new JLabel("New name:"), BorderLayout.WEST);
        panel.add(field, BorderLayout.CENTER);
        panel.add(applyButton, BorderLayout.EAST);

        JOptionPane optionPane = new JOptionPane(panel, JOptionPane.PLAIN_MESSAGE, JOptionPane.DEFAULT_OPTION, null, new Object[]{});
        JDialog dialog = optionPane.createDialog(owner, "Rename: " + entity.getName());
        applyButton.addActionListener(e -> {
            String newName = field.getText().trim();
            if (!newName.isEmpty() && !newName.equals(entity.getName())) {
                renameFurniture(entity, newName);
                refreshTrees();
            }
            dialog.dispose();
        });
        field.addActionListener(e -> applyButton.doClick());
        dialog.setVisible(true);
    }

    private void renameEntity(JTree tree, Entity entity) {
        String newName = (String)JOptionPane.showInputDialog(owner,
            "New entity name:", "Rename entity",
            JOptionPane.PLAIN_MESSAGE, null, null, entity.getName());
        if (newName == null || newName.trim().isEmpty() || newName.equals(entity.getName()))
            return;
        renameFurniture(entity, newName.trim());
        refreshTrees();
    }

    private void refreshTrees() {
        String filter = sh3dSearchField != null ? sh3dSearchField.getText().toLowerCase().trim() : "";
        List<Entity> allEntities = new ArrayList<>(controller.getLightEntities());
        allEntities.addAll(controller.getOtherEntities());
        buildEntitiesGroupsTree(detectedLightsTree, allEntities.stream()
            .filter(e -> filter.isEmpty() || e.getName().toLowerCase().contains(filter))
            .collect(Collectors.groupingBy(e -> e.getName().split("\\.")[0])));
        checkEntities();
    }

    private static class HaEntityNode {
        final String entityId;
        final boolean matched;
        HaEntityNode(String entityId, boolean matched) { this.entityId = entityId; this.matched = matched; }
        @Override public String toString() {
            int dot = entityId.indexOf('.');
            return dot >= 0 ? entityId.substring(dot + 1) : entityId;
        }
    }

    private void checkEntities() {
        List<String> haIds = controller.getHaApiClient().getHaSelectedEntityIds(controller.getLightEntities(), controller.getOtherEntities());
        java.util.Set<String> sh3dIds = new java.util.HashSet<>();
        for (Entity e : controller.getLightEntities()) sh3dIds.add(e.getName());
        for (Entity e : controller.getOtherEntities()) sh3dIds.add(e.getName());
        String filter = haSearchField != null ? haSearchField.getText().toLowerCase().trim() : "";

        // Right tree: SH3D entities first (green=found, orange=not found), then remaining HA entities
        DefaultMutableTreeNode root = new DefaultMutableTreeNode("HA Entities");
        java.util.Map<String, DefaultMutableTreeNode> domains = new java.util.LinkedHashMap<>();

        // Pass 1: SH3D entities sorted by domain
        java.util.List<String> sh3dSorted = new java.util.ArrayList<>(sh3dIds);
        java.util.Collections.sort(sh3dSorted);
        for (String entityId : sh3dSorted) {
            if (!filter.isEmpty() && !entityId.toLowerCase().contains(filter)) continue;
            int dot = entityId.indexOf('.');
            String domain = dot >= 0 ? entityId.substring(0, dot) : entityId;
            domains.computeIfAbsent(domain, d -> { DefaultMutableTreeNode n = new DefaultMutableTreeNode(d); root.add(n); return n; });
            DefaultMutableTreeNode domainNode = domains.get(domain);
            boolean matched = haIds.contains(entityId);
            domainNode.add(new DefaultMutableTreeNode(new HaEntityNode(entityId, matched)));
            domainNode.setUserObject(domain + " (" + domainNode.getChildCount() + ")");
        }
        // Pass 2: remaining HA entities not in SH3D
        for (String entityId : haIds) {
            if (sh3dIds.contains(entityId)) continue;
            if (!filter.isEmpty() && !entityId.toLowerCase().contains(filter)) continue;
            int dot = entityId.indexOf('.');
            String domain = dot >= 0 ? entityId.substring(0, dot) : entityId;
            domains.computeIfAbsent(domain, d -> { DefaultMutableTreeNode n = new DefaultMutableTreeNode(d); root.add(n); return n; });
            DefaultMutableTreeNode domainNode = domains.get(domain);
            domainNode.add(new DefaultMutableTreeNode(new HaEntityNode(entityId, false)));
            domainNode.setUserObject(domain + " (" + domainNode.getChildCount() + ")");
        }
           
        DefaultTreeModel model = (DefaultTreeModel) otherEntitiesTree.getModel();
        model.setRoot(root);
        model.reload();
        if (haAccordionCheckbox != null && haAccordionCheckbox.isSelected()) {
            expandFirstDomain(otherEntitiesTree);
        } else {
            for (int i = 0; i < otherEntitiesTree.getRowCount(); i++)
                otherEntitiesTree.expandRow(i);
        }
        ((DefaultTreeModel) detectedLightsTree.getModel()).reload();
        if (sh3dAccordionCheckbox != null && sh3dAccordionCheckbox.isSelected()) {
            expandFirstDomain(detectedLightsTree);
        } else {
            for (int i = 0; i < detectedLightsTree.getRowCount(); i++)
                detectedLightsTree.expandRow(i);
        }
    }

    private static final java.util.Set<String> SUPPORTED_DOMAINS = new java.util.HashSet<>(
        java.util.Arrays.asList("binary_sensor", "light", "switch", "sensor", "cover", "person", "device"));

    private DefaultMutableTreeNode buildEntityTree(java.util.List<String> entities, String filter, java.util.Set<String> enabledDomains) {
        String f = filter.toLowerCase();
        DefaultMutableTreeNode root = new DefaultMutableTreeNode("Entities");
        Map<String, DefaultMutableTreeNode> domains = new java.util.TreeMap<>();
        for (String entityId : entities) {
            int dot = entityId.indexOf('.');
            String domain = dot >= 0 ? entityId.substring(0, dot) : entityId;
            if (!enabledDomains.isEmpty() && !enabledDomains.contains(domain)) continue;
            if (!f.isEmpty() && !entityId.toLowerCase().contains(f)) continue;
            String name = dot >= 0 ? entityId.substring(dot + 1) : "";
            domains.computeIfAbsent(domain, d -> {
                DefaultMutableTreeNode n = new DefaultMutableTreeNode(d);
                root.add(n);
                return n;
            });
            domains.get(domain).add(new DefaultMutableTreeNode(name));
            DefaultMutableTreeNode domainNode = domains.get(domain);
            domainNode.setUserObject(domain + " (" + domainNode.getChildCount() + ")");
        }
        return root;
    }

    private java.util.Set<String> enabledDomains(java.util.Map<String, javax.swing.JCheckBox> checkboxes) {
        java.util.Set<String> s = new java.util.HashSet<>();
        checkboxes.forEach((d, cb) -> { if (cb.isSelected()) s.add(d); });
        return s;
    }

    private int countLeaves(DefaultMutableTreeNode node) {
        if (node.isLeaf()) return 1;
        int count = 0;
        for (int i = 0; i < node.getChildCount(); i++)
            count += countLeaves((DefaultMutableTreeNode) node.getChildAt(i));
        return count;
    }

    private java.util.Set<String> selectedDomains(java.util.Map<String, javax.swing.JCheckBoxMenuItem> items) {
        java.util.Set<String> s = new java.util.HashSet<>();
        items.forEach((d, item) -> { if (item.isSelected()) s.add(d); });
        return s;
    }

    private void showEntitiesList(java.util.List<String> entities) {
        java.util.Set<String> allDomains = new java.util.TreeSet<>();
        for (String e : entities) { int d = e.indexOf('.'); if (d > 0) allDomains.add(e.substring(0, d)); }

        java.util.Map<String, javax.swing.JCheckBoxMenuItem> domainItems = new java.util.LinkedHashMap<>();
        JPopupMenu domainPopup = new JPopupMenu();
        for (String domain : allDomains) {
            javax.swing.JCheckBoxMenuItem item = new javax.swing.JCheckBoxMenuItem(domain, SUPPORTED_DOMAINS.contains(domain));
            domainItems.put(domain, item);
            domainPopup.add(item);
        }

        JButton filterButton = new JButton("Filter domains \u25bc");
        filterButton.addActionListener(e ->
            domainPopup.show(filterButton, 0, filterButton.getHeight()));

        JTextField searchField = new JTextField(20);

        JLabel countLabel = new JLabel();
        countLabel.setForeground(java.awt.Color.GRAY);

        // Selected list — rebuilt whenever entities change
        DefaultListModel<String> selectedModel = new DefaultListModel<>();
        javax.swing.border.TitledBorder selectedBorder = javax.swing.BorderFactory.createTitledBorder("Selected (0)");
        JList<String> selectedList = new JList<>(selectedModel);
        selectedList.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if (!isSelected) setForeground(new java.awt.Color(0, 140, 0));
                return this;
            }
        });
        JScrollPane selectedScroll = new JScrollPane(selectedList);
        selectedScroll.setBorder(selectedBorder);
        selectedScroll.setPreferredSize(new java.awt.Dimension(500, 100));

        Runnable[] refreshRef = new Runnable[1];
        DefaultMutableTreeNode root = buildEntityTree(entities, "", selectedDomains(domainItems));
        DefaultTreeModel model = new DefaultTreeModel(root);
        JTree tree = new JTree(model);
        tree.setRootVisible(false);

        Runnable rebuildSelected = () -> {
            java.util.Set<String> sh3dIds = new java.util.HashSet<>();
            for (Entity e : controller.getLightEntities()) sh3dIds.add(e.getName());
            for (Entity e : controller.getOtherEntities()) sh3dIds.add(e.getName());
            selectedModel.clear();
            java.util.List<String> sorted = new java.util.ArrayList<>(sh3dIds);
            java.util.Collections.sort(sorted);
            for (String id : sorted) {
                if (entities.contains(id)) selectedModel.addElement(id);
            }
            selectedBorder.setTitle("Selected (" + selectedModel.size() + ")");
            selectedScroll.repaint();
        };
        rebuildSelected.run();

        refreshRef[0] = () -> {
            DefaultMutableTreeNode newRoot = buildEntityTree(entities, searchField.getText(), selectedDomains(domainItems));
            model.setRoot(newRoot);
            int shown = countLeaves(newRoot);
            countLabel.setText(shown + " of " + entities.size());
        };
        refreshRef[0].run();
        searchField.getDocument().addDocumentListener(new SimpleDocumentListener() {
            @Override public void executeUpdate(DocumentEvent e) { refreshRef[0].run(); }
        });
        domainItems.values().forEach(item -> item.addActionListener(e -> refreshRef[0].run()));

        // Listen for entity changes while dialog is open
        PropertyChangeListener entityChangeListener = ev -> EventQueue.invokeLater(() -> {
            rebuildSelected.run();
            refreshRef[0].run();
        });
        controller.addPropertyChangeListener(Controller.Property.NUMBER_OF_RENDERS, entityChangeListener);

        JScrollPane scroll = new JScrollPane(tree);
        scroll.setPreferredSize(new java.awt.Dimension(500, 310));

        JPanel topRow = new JPanel(new BorderLayout(4, 0));
        topRow.add(filterButton, BorderLayout.WEST);
        topRow.add(searchField, BorderLayout.CENTER);
        topRow.add(countLabel, BorderLayout.EAST);

        JPanel top = new JPanel(new BorderLayout(0, 4));
        top.add(selectedScroll, BorderLayout.NORTH);
        top.add(topRow, BorderLayout.SOUTH);

        JPanel content = new JPanel(new BorderLayout(0, 4));
        content.add(top, BorderLayout.NORTH);
        content.add(scroll, BorderLayout.CENTER);

        JOptionPane.showMessageDialog(owner, content,
            "Select entities",
            JOptionPane.PLAIN_MESSAGE);

        // Clean up listener when dialog closes
        controller.removePropertyChangeListener(Controller.Property.NUMBER_OF_RENDERS, entityChangeListener);
    }

    private JTextField createSearchField(String placeholder, Runnable onChange) {
        JTextField field = new JTextField();
        // Draw placeholder text manually
        field.putClientProperty("JTextField.placeholderText", placeholder);
        field.getDocument().addDocumentListener(new SimpleDocumentListener() {
            @Override public void executeUpdate(DocumentEvent e) { onChange.run(); }
        });
        // Paint placeholder manually for L&Fs that ignore putClientProperty
        field.addFocusListener(new java.awt.event.FocusAdapter() {
            public void focusGained(java.awt.event.FocusEvent e) { field.repaint(); }
            public void focusLost(java.awt.event.FocusEvent e) { field.repaint(); }
        });
        field.setUI(new javax.swing.plaf.basic.BasicTextFieldUI() {
            @Override protected void paintSafely(java.awt.Graphics g) {
                super.paintSafely(g);
                if (field.getText().isEmpty() && !field.hasFocus()) {
                    g.setColor(java.awt.Color.LIGHT_GRAY);
                    java.awt.Insets ins = field.getInsets();
                    g.drawString(placeholder, ins.left + 2, field.getHeight() - ins.bottom - 4);
                }
            }
        });
        return field;
    }

    private JPanel wrapWithClearButton(JTextField field) {
        JPanel panel = new JPanel(new BorderLayout(2, 0));
        JButton clearBtn = new JButton("\u2715");
        clearBtn.setMargin(new java.awt.Insets(0, 4, 0, 4));
        clearBtn.setFocusable(false);
        clearBtn.addActionListener(e -> field.setText(""));
        panel.add(field, BorderLayout.CENTER);
        panel.add(clearBtn, BorderLayout.EAST);
        return panel;
    }

    private void copyToClipboard(String text) {
        java.awt.datatransfer.StringSelection sel = new java.awt.datatransfer.StringSelection(text);
        java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(sel, sel);
    }

    private Entity findEntityByName(String entityId) {
        for (Entity e : controller.getLightEntities())
            if (e.getName().equals(entityId)) return e;
        for (Entity e : controller.getOtherEntities())
            if (e.getName().equals(entityId)) return e;
        return null;
    }

    private void openEntityInHomeAssistant(String entityId) {
        String haUrl = controller.getHaApiClient().getHaUrl();
        if (haUrl == null || haUrl.isEmpty()) {
            JOptionPane.showMessageDialog(owner,
                "Set the Home Assistant URL first.",
                resource.getString("HomeAssistantFloorPlan.Panel.error.title"),
                JOptionPane.WARNING_MESSAGE);
            return;
        }
        try {
            java.awt.Desktop.getDesktop().browse(new java.net.URI(
                haUrl + "/history?entity_id=" + java.net.URLEncoder.encode(entityId, "UTF-8")));
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(owner,
                "Could not open browser: " + ex.getMessage(),
                resource.getString("HomeAssistantFloorPlan.Panel.error.title"),
                JOptionPane.ERROR_MESSAGE);
        }
    }

    private void collapseOtherDomains(JTree tree, TreePath expandedPath) {
        if (expandedPath.getPathCount() != 2) return; // only act on domain-level nodes
        Object expandedNode = expandedPath.getLastPathComponent();
        DefaultMutableTreeNode root = (DefaultMutableTreeNode) tree.getModel().getRoot();
        for (int i = 0; i < root.getChildCount(); i++) {
            DefaultMutableTreeNode child = (DefaultMutableTreeNode) root.getChildAt(i);
            if (child != expandedNode)
                tree.collapsePath(new TreePath(child.getPath()));
        }
    }

    private void collapseAllDomains(JTree tree) {
        DefaultMutableTreeNode root = (DefaultMutableTreeNode) tree.getModel().getRoot();
        for (int i = 0; i < root.getChildCount(); i++)
            tree.collapsePath(new TreePath(((DefaultMutableTreeNode) root.getChildAt(i)).getPath()));
    }

    private void expandFirstDomain(JTree tree) {
        DefaultMutableTreeNode root = (DefaultMutableTreeNode) tree.getModel().getRoot();
        if (root.getChildCount() > 0) {
            // collapse all first
            for (int i = 0; i < root.getChildCount(); i++)
                tree.collapsePath(new TreePath(((DefaultMutableTreeNode) root.getChildAt(i)).getPath()));
            // then expand first
            DefaultMutableTreeNode first = (DefaultMutableTreeNode) root.getChildAt(0);
            tree.expandPath(new TreePath(first.getPath()));
        }
    }

    public static JPanel labelWithHelp(Component parent, JLabel label, String message) {
        JPanel p = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 2, 0));
        p.add(label);
        p.add(createHelpButton(parent, message));
        return p;
    }

    public static JButton createHelpButton(Component parent, String message) {
        JButton btn = new JButton("?");
        btn.setMargin(new java.awt.Insets(0, 4, 0, 4));
        btn.setFont(btn.getFont().deriveFont(java.awt.Font.BOLD, 10f));
        btn.setFocusPainted(false);
        btn.addActionListener(e ->
            JOptionPane.showMessageDialog(parent, message, "Help", JOptionPane.INFORMATION_MESSAGE));
        return btn;
    }

    /* Renames every piece of furniture backing the entity (the entity name is the furniture name). */
    private static void renameFurniture(Entity entity, String newName) {
        for (com.eteks.sweethome3d.model.HomePieceOfFurniture piece : entity.getPiecesOfFurniture())
            piece.setName(newName);
    }

    private void updateLastFetchedLabel() {
        long t = controller.getHaApiClient().getHaEntityCacheTime();
        if (t == 0) {
            haLastFetchedLabel.setText("");
        } else {
            java.text.DateFormat fmt = java.text.DateFormat.getDateTimeInstance(
                java.text.DateFormat.MEDIUM, java.text.DateFormat.MEDIUM, Locale.getDefault());
            haLastFetchedLabel.setText("Last fetch: " + fmt.format(new java.util.Date(t)));
        }
    }

    private void updateTokenStatusLabel() {
        String token = controller.getHaApiClient().getHaApiToken();
        if (token != null && !token.isEmpty()) {
            haTokenStatusLabel.setText("<html><font color='green'>&#9679; Connected</font></html>");
        } else {
            haTokenStatusLabel.setText("<html><font color='gray'>&#9679; Not logged in</font></html>");
        }
    }

    /* Pings the HA API in the background so the status label reflects reality instead of
     * just "a token is stored" - a revoked/expired token otherwise still shows Connected
     * until the next fetch fails. */
    public void verifyHaConnectionAsync() {
        String token = controller.getHaApiClient().getHaApiToken();
        if (token == null || token.isEmpty())
            return;
        haTokenStatusLabel.setText("<html><font color='gray'>&#9679; Checking...</font></html>");
        new Thread(() -> {
            boolean valid = controller.getHaApiClient().isHaApiTokenValid();
            EventQueue.invokeLater(() -> {
                if (valid)
                    setTokenStatusConnected();
                else
                    setTokenStatusExpired();
            });
        }).start();
    }

    private void setTokenStatusConnected() {
        haTokenStatusLabel.setText("<html><font color='green'>&#9679; Connected</font></html>");
    }

    private void setTokenStatusExpired() {
        haTokenStatusLabel.setText("<html><font color='#CC0000'>&#9679; Login expired - please log in again</font></html>");
    }

    private void triggerFetchEntities(boolean showListAfter) {
        fetchEntitiesButton.setEnabled(false);
        fetchEntitiesButton.setText(resource.getString("HomeAssistantFloorPlan.Panel.fetchEntitiesButton.loading.text"));
        new Thread(() -> {
            try {
                java.util.List<String> entities = controller.getHaApiClient().fetchEntitiesFromHomeAssistant();
                EventQueue.invokeLater(() -> {
                    fetchEntitiesButton.setEnabled(true);
                    fetchEntitiesButton.setText(resource.getString("HomeAssistantFloorPlan.Panel.fetchEntitiesButton.text"));
                    showEntitiesButton.setEnabled(true);
                    haEntityCountLabel.setText(entities.size() + " entities, " + controller.getHaApiClient().getLastDeviceCount() + " devices");
                    updateLastFetchedLabel();
                    checkEntities();
                    /* A fetch that actually returned entities is the strongest possible proof
                     * the token is valid right now - no need to wait for the next dialog open. */
                    setTokenStatusConnected();
                    if (controller.getHaApiClient().getLastDeviceFetchWarning() != null)
                        JOptionPane.showMessageDialog(owner,
                            controller.getHaApiClient().getLastDeviceFetchWarning(),
                            resource.getString("HomeAssistantFloorPlan.Panel.error.title"),
                            JOptionPane.WARNING_MESSAGE);
                    if (showListAfter)
                        showEntitiesList(entities);
                });
            } catch (Exception ex) {
                EventQueue.invokeLater(() -> {
                    fetchEntitiesButton.setEnabled(true);
                    /* HTTP 401 specifically means the token was rejected - anything else
                     * (timeout, DNS, 5xx, ...) isn't necessarily an auth problem, so the
                     * status is left alone rather than falsely claiming "expired". */
                    if (ex.getMessage() != null && ex.getMessage().contains("401"))
                        setTokenStatusExpired();
                    fetchEntitiesButton.setText(resource.getString("HomeAssistantFloorPlan.Panel.fetchEntitiesButton.text"));
                    JOptionPane.showMessageDialog(owner,
                        resource.getString("HomeAssistantFloorPlan.Panel.error.fetchFailed.text") + "\n" + ex.getMessage(),
                        resource.getString("HomeAssistantFloorPlan.Panel.error.title"),
                        JOptionPane.ERROR_MESSAGE);
                });
            }
        }).start();
    }
}
