package tcraft;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Labeled;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TreeTableColumn;
import javafx.scene.control.TreeTableView;
import javafx.scene.text.Text;

/// JavaFX-only localization. Kept out of Lang so StartupWindow can load before JavaFX exists.
public final class LangFx {

    private LangFx() {
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void localize(Node node) {
        if (node == null || Lang.mode == 0) return;
        if (node instanceof Labeled l) {
            String s = l.getText();
            if (s != null && !s.isEmpty()) l.setText(Lang.t(s));
            localize(l.getGraphic());
        } else if (node instanceof Text tx) {
            String s = tx.getText();
            if (s != null && !s.isEmpty()) tx.setText(Lang.t(s));
        }
        if (node instanceof ComboBox<?> combo) {
            javafx.collections.ObservableList items = combo.getItems();
            for (int i = 0; i < items.size(); i++) {
                Object item = items.get(i);
                if (item instanceof String s) {
                    String translated = Lang.t(s);
                    if (!translated.equals(s)) items.set(i, translated);
                }
            }
        }
        if (node instanceof ChoiceBox<?> choice) {
            javafx.collections.ObservableList items = choice.getItems();
            for (int i = 0; i < items.size(); i++) {
                Object item = items.get(i);
                if (item instanceof String s) {
                    String translated = Lang.t(s);
                    if (!translated.equals(s)) items.set(i, translated);
                }
            }
        }
        if (node instanceof TextInputControl c) {
            String hint = c.getPromptText();
            if (hint != null && !hint.isEmpty()) c.setPromptText(Lang.t(hint));
        }
        if (node instanceof TableView<?> table) {
            for (TableColumn<?, ?> column : table.getColumns()) localizeColumn(column);
        }
        if (node instanceof TreeTableView<?> table) {
            for (TreeTableColumn<?, ?> column : table.getColumns()) localizeTreeColumn(column);
        }
        if (node instanceof MenuBar bar) {
            for (Menu menu : bar.getMenus()) localizeMenuItem(menu);
        }
        if (node instanceof MenuButton button) {
            for (MenuItem item : button.getItems()) localizeMenuItem(item);
        }
        if (node instanceof TabPane tabs) {
            for (Tab tab : tabs.getTabs()) {
                if (tab.getText() != null && !tab.getText().isEmpty()) tab.setText(Lang.t(tab.getText()));
                localize(tab.getContent());
            }
        }
        if (node instanceof DialogPane pane) {
            String header = pane.getHeaderText();
            if (header != null && !header.isEmpty()) pane.setHeaderText(Lang.t(header));
        }
        Object tip = node.getProperties().get("tclTooltip");
        if (tip instanceof Tooltip tt) {
            tt.setText(Lang.t(tt.getText()));
        }
        if (node instanceof Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) localize(child);
        }
    }

    private static void localizeMenuItem(MenuItem item) {
        if (item == null) return;
        if (item.getText() != null && !item.getText().isEmpty()) item.setText(Lang.t(item.getText()));
        if (item instanceof Menu menu) {
            for (MenuItem child : menu.getItems()) localizeMenuItem(child);
        }
    }

    private static void localizeColumn(TableColumn<?, ?> column) {
        if (column == null) return;
        if (column.getText() != null && !column.getText().isEmpty()) column.setText(Lang.t(column.getText()));
        for (TableColumn<?, ?> child : column.getColumns()) localizeColumn(child);
    }

    private static void localizeTreeColumn(TreeTableColumn<?, ?> column) {
        if (column == null) return;
        if (column.getText() != null && !column.getText().isEmpty()) column.setText(Lang.t(column.getText()));
        for (TreeTableColumn<?, ?> child : column.getColumns()) localizeTreeColumn(child);
    }
}
