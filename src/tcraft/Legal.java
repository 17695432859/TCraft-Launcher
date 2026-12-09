package tcraft;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/// First-run consent gate and public legal-document addresses.
public final class Legal {

    public static final String VERSION = "2026-12-04";
    public static final String TERMS_URL =
            "https://damianjiang.github.io/TCraft-Launcher/wiki/legal/terms.html";
    public static final String PRIVACY_URL =
            "https://damianjiang.github.io/TCraft-Launcher/wiki/legal/privacy.html";

    private static final String ACCEPT_KEY = "LegalAcceptedVersion";

    private Legal() {
    }

    /// Shows the consent dialog until the current document version is accepted.
    public static void ensureAccepted(MainWindow win) {
        if (win == null) return;
        if (VERSION.equals(Data.get().get(ACCEPT_KEY, ""))) return;
        show(win);
    }

    private static void show(MainWindow win) {
        VBox card = new VBox(0);
        card.setPadding(new Insets(24, 26, 22, 26));
        card.setPrefWidth(520);
        card.setMinWidth(480);
        card.setMaxWidth(540);
        card.setBackground(Ui.fill(Theme.dialogBg, 8));
        card.setEffect(Theme.shadow(24, 4, 0.34, Theme.text));

        Label title = Ui.semi(Lang.t("欢迎使用 TCraft Launcher"), 24, Theme.accentText());
        title.setWrapText(true);
        Region line = Ui.line(Theme.accentDark, 2);
        line.setMaxWidth(Double.MAX_VALUE);

        Label intro = Ui.label(Lang.t("首次使用前，请阅读并同意以下法律文档："), 14, Theme.text);
        intro.setWrapText(true);
        intro.setPadding(new Insets(16, 0, 4, 0));

        Hyperlink terms = link("用户协议", TERMS_URL, win);
        Hyperlink privacy = link("隐私政策", PRIVACY_URL, win);
        Label separator = Ui.label(" · ", 14, Theme.gray3);
        HBox links = new HBox(2, terms, separator, privacy);
        links.setAlignment(Pos.CENTER_LEFT);
        links.setPadding(new Insets(0, 0, 12, 0));

        Label note = Ui.label(Lang.t("点击链接会打开浏览器。不同意将立即退出启动器。"), 12.5, Theme.gray2);
        note.setWrapText(true);

        Label version = Ui.label(Lang.t("协议版本") + " " + VERSION, 11.5, Theme.gray3);
        version.setPadding(new Insets(10, 0, 0, 0));

        HBox actions = new HBox(12);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.setPadding(new Insets(18, 0, 0, 0));
        actions.getChildren().addAll(
                Ui.button(Lang.t("不同意并退出"), Ui.BTN_NORMAL, () -> {
                    win.closeModal();
                    Platform.exit();
                }),
                Ui.button(Lang.t("同意并继续"), Ui.BTN_HIGHLIGHT, () -> {
                    Data data = Data.get();
                    data.set(ACCEPT_KEY, VERSION);
                    data.flushSave();
                    win.closeModal();
                }));

        card.getChildren().addAll(title, line, intro, links, note, version, actions);
        win.showModal(card, false, Theme.modalMask);
    }

    private static Hyperlink link(String text, String url, MainWindow win) {
        Hyperlink link = new Hyperlink(Lang.t(text));
        link.setFont(Theme.font(14));
        link.setTextFill(Theme.accentText());
        link.setCursor(Cursor.HAND);
        link.setStyle("-fx-padding: 0; -fx-border-color: transparent; -fx-underline: true;");
        link.setOnAction(e -> {
            if (!Shell.openUrl(url)) win.toast(Lang.t("无法打开链接"), url, 3);
        });
        return link;
    }
}
