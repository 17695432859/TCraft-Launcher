package tcraft;

import javafx.animation.RotateTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.util.Duration;

import javafx.animation.Timeline;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Interpolator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class PageDownload implements Page {

    private final MainWindow win;
    private final Data data = Data.get();

    public PageDownload(MainWindow win) {
        this.win = win;
    }

    @Override
    public double leftWidth() {
        return Lang.mode == 1 ? 190 : 160;
    }

    @Override
    public String sectionKey() {
        return data.downloadCategory;
    }

    @Override
    public Node left() {
        VBox panel = new VBox(0);
        panel.setPadding(new Insets(18, 0, 0, 0));
        panel.setMaxWidth(Double.MAX_VALUE);
        panel.setMaxHeight(Double.MAX_VALUE);
        String cat = data.downloadCategory;
        panel.getChildren().add(category("原版游戏", "box", "原版游戏"));
        Label group = Ui.label("社区资源", 12, Theme.text);
        group.setOpacity(0.6);
        VBox.setMargin(group, new Insets(20, 5, 4, 13));
        panel.getChildren().add(group);
        panel.getChildren().add(category("Mod", "puzzle", "Mod"));
        panel.getChildren().add(category("整合包", "package", "整合包"));
        panel.getChildren().add(category("数据包", "file-box", "数据包"));
        panel.getChildren().add(category("资源包", "image", "资源包"));
        panel.getChildren().add(category("光影包", "sun", "光影包"));
        panel.getChildren().add(category("世界", "earth", "世界"));
        panel.getChildren().add(category("收藏夹", "heart", "收藏夹"));
        return panel;
    }

    private Node category(String title, String icon, String key) {
        Ui.ListItem item = new Ui.ListItem(Theme.icon(icon, 17, Theme.text), title, null, 36);
        item.setUserData(key);
        item.setSelected(key.equals(data.downloadCategory));
        StackPane refresh = Ui.iconButton("refresh-cw", 22, 13, "刷新", () -> {
            data.downloadCategory = key;
            win.toast("正在刷新", title, 0);
            if ("原版游戏".equals(key)) {
                data.refreshVersions(true, () -> {
                    if ("download".equals(win.currentKey) && key.equals(data.downloadCategory)) {
                        win.refreshRight(false);
                    }
                });
            }
            clearResourceCache(key);
            win.refreshRight(false);
        });
        refresh.addEventHandler(MouseEvent.MOUSE_CLICKED, e -> e.consume());
        refresh.addEventFilter(MouseEvent.MOUSE_CLICKED, e -> {
            if (Performance.lowEnd()) return;
            RotateTransition rt = new RotateTransition(Duration.millis(520), refresh);
            rt.setByAngle(360);
            rt.play();
        });
        item.addAction(refresh);
        item.setOnMouseClicked(e -> {
            if (key.equals(data.downloadCategory)) return;
            data.downloadCategory = key;
            win.refreshRight(false);
        });
        VBox.setMargin(item, new Insets(0, 0, 1, 0));
        return item;
    }

    @Override
    public Node right() {
        ScrollPane scroll = Ui.scroll(new StackPane());
        contentScroll = scroll;
        scroll.setPadding(new Insets(0));
        VBox page = new VBox();
        page.setPadding(new Insets(22, 25, 24, 25));
        page.setFillWidth(true);
        page.setMaxWidth(Double.MAX_VALUE);
        scroll.setContent(page);
        buildContent(page);
        if (ZhEngine.chineseUi()) {
            if (!ZhEngine.installed()) {
                javafx.application.Platform.runLater(() -> ZhEngineInstaller.promptIfMissing(win));
            } else if (data.getBool("AutoCheckZhEngine", true)) {
                javafx.application.Platform.runLater(() -> ZhEngineInstaller.checkSilently(win));
            }
        }
        ensureStartLayer();
        StackPane root = new StackPane(scroll, startLayer);
        root.setMaxWidth(Double.MAX_VALUE);
        root.setMaxHeight(Double.MAX_VALUE);
        startLayer.setPickOnBounds(false);
        StackPane.setAlignment(startLayer, Pos.BOTTOM_CENTER);
        StackPane.setMargin(startLayer, new Insets(0, 0, 20, 0));
        showStartButton(inSelectPage && "原版游戏".equals(data.downloadCategory));
        return root;
    }

    // The bar has to exist before the select page is opened, otherwise the first
    // version click creates a node that is not in the scene and nothing shows.
    private void ensureStartLayer() {
        if (startLayer != null) return;
        startButton = Ui.extraTextButton("download", "开始下载", this::startInstallFromSelect);
        startButton.setVisible(false);
        startLayer = new StackPane(startButton);
        startLayer.setAlignment(Pos.BOTTOM_CENTER);
        startLayer.setPadding(new Insets(0, 0, 20, 0));
        startLayer.setVisible(false);
    }

    private void buildContent(VBox page) {
        page.getChildren().clear();
        switch (data.downloadCategory) {
            case "原版游戏" -> buildVanilla(page);
            case "世界" -> buildResources(page, "世界");
            case "收藏夹" -> buildFavorites(page);
            default -> buildResources(page, data.downloadCategory);
        }
    }

    private VBox vanillaBox;
    private VBox selectBox;
    private StackPane pagesOverlap;
    private volatile Data.McVersion selectVersion;
    private TextField selectNameField;
    private StackPane selectIcon;
    private Label renameHint;
    private StackPane restoreBtn;
    private boolean inSelectPage;
    private boolean nameEdited;
    private boolean settingName;
    private VBox hintBox;
    private final java.util.List<LoaderCard> loaderCardList = new java.util.ArrayList<>();
    private final Map<String, String> sel = new java.util.HashMap<>();
    private final Map<String, Integer> versionPages = new java.util.HashMap<>();
    private StackPane startLayer;
    private StackPane startButton;
    private ScrollPane contentScroll;
    private boolean installing;
    private final java.util.Set<String> installerTasks = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static class LoaderCard {
        String key;
        String title;
        String blockImg;
        String loaderKey;
        boolean installerOnly;
        Ui.Card card;
        Node statusIcon;
        Label statusLabel;
        StackPane clearBtn;
        StackPane restoreBtn;
        VBox list;
        String error; // 错误文案 null 表示正常
        boolean available = true;
        java.util.List<String> versions;
        boolean fetched;
        int requestSeq;
        int pageNo;
    }

    private void buildVanilla(VBox page) {
        vanillaBox = new VBox(0);
        vanillaBox.setMaxWidth(Double.MAX_VALUE);
        Ui.LoadCard versionLoad = null;
        if (data.versions.isEmpty()) {
            versionLoad = new Ui.LoadCard("正在获取 Minecraft 版本列表", "连接 Mojang…");
            StackPane box = new StackPane(versionLoad);
            box.setAlignment(Pos.TOP_CENTER);
            box.setPadding(new Insets(30, 0, 0, 0));
            box.setPickOnBounds(false);
            vanillaBox.getChildren().add(box);
        }
        final Ui.LoadCard loadRef = versionLoad;
        data.refreshVersions(false, () -> {
            if (win.currentPageNode() != this) return;
            if (inSelectPage) return;
            if ("download".equals(win.currentKey) && "原版游戏".equals(data.downloadCategory)) {
                win.refreshRight();
            }
        }, p -> {
            if (loadRef == null) return;
            javafx.application.Platform.runLater(() -> {
                loadRef.setProgress(p);
                loadRef.setStage(Lang.t(p >= 1 ? "解析版本列表…" : "下载版本清单…"));
            });
        });
        Data.McVersion release = data.firstOf("release");
        Data.McVersion snapshot = data.firstOf("snapshot");
        if (data.versions.isEmpty()) {
            page.getChildren().add(vanillaBox);
            return;
        }
        if (data.isFallbackVersions()) {
            vanillaBox.getChildren().add(Ui.hint(
                    Lang.t("当前是离线兜底数据：官方版本清单拉取失败，版本与时间可能不完整。")
                            + Lang.t("联网后点「刷新」即可获取真实清单。"), 2));
        }
        Ui.Card latest = Ui.card("最新版本");
        latest.setSpacing(0);
        latest.setContentPadding(new Insets(4, 12, 10, 12));
        if (release != null) {
            Data.McVersion copy = new Data.McVersion(release.id, release.type, release.time);
            copy.lore = data.isFallbackVersions() ? Lang.t("离线兜底数据 · ") + release.time
                    : Lang.t("最新正式版，发布于 ") + release.time;
            latest.add(versionRow(copy, true));
        }
        if (snapshot != null) {
            Data.McVersion copy = new Data.McVersion(snapshot.id, snapshot.type, snapshot.time);
            copy.lore = data.isFallbackVersions() ? Lang.t("离线兜底数据 · ") + snapshot.time
                    : Lang.t("最新预览版，发布于 ") + snapshot.time;
            latest.add(versionRow(copy, true));
        }
        VBox.setMargin(latest, new Insets(0, 0, 15, 0));
        vanillaBox.getChildren().add(latest);

        for (String group : new String[]{"正式版", "预览版", "远古版", "愚人节版"}) {
            List<Data.McVersion> list = data.versionsOf(group);
            if (list.isEmpty()) continue;
            Ui.Card card = Ui.card(group);
            card.setContentPadding(new Insets(0, 12, 10, 12));
            VBox rows = new VBox(0);
            card.add(rows);
            card.setLazyContent(() -> renderVanillaGroup(rows, group, list));
            card.setCollapsed(true);
            VBox.setMargin(card, new Insets(0, 0, 15, 0));
            vanillaBox.getChildren().add(card);
        }

        selectBox = new VBox(0);
        selectBox.setMaxWidth(Double.MAX_VALUE);
        selectBox.setVisible(false);
        selectBox.setManaged(false);
        pagesOverlap = new StackPane(vanillaBox, selectBox);
        pagesOverlap.setPickOnBounds(false);
        StackPane.setAlignment(vanillaBox, Pos.TOP_LEFT);
        StackPane.setAlignment(selectBox, Pos.TOP_LEFT);
        pagesOverlap.setMaxWidth(Double.MAX_VALUE);
        page.getChildren().add(pagesOverlap);
        // A rebuild must not drop the user back to the list with the selection
        // still remembered, so the select page is restored here.
        if (inSelectPage && selectVersion != null) {
            ensureSelectPage();
            vanillaBox.setVisible(false);
            vanillaBox.setManaged(false);
            selectBox.setVisible(true);
            selectBox.setManaged(true);
            selectBox.setOpacity(1);
            selectBox.setTranslateX(0);
            updateStartButton();
        }
    }

    private void renderVanillaGroup(VBox rows, String group, List<Data.McVersion> list) {
        rows.getChildren().clear();
        final int pageSize = 12;
        int pages = Math.max(1, (list.size() + pageSize - 1) / pageSize);
        int page = Math.max(0, Math.min(versionPages.getOrDefault(group, 0), pages - 1));
        versionPages.put(group, page);
        int from = page * pageSize;
        int to = Math.min(from + pageSize, list.size());
        for (int i = from; i < to; i++) rows.getChildren().add(versionRow(list.get(i), false));
        if (pages > 1) {
            rows.getChildren().add(Ui.pager(page, pages, list.size(), p -> {
                versionPages.put(group, p);
                renderVanillaGroup(rows, group, list);
            }));
        }
    }


    private void ensureSelectPage() {
        if (selectNameField == null) buildSelectPage();
    }

    private void buildSelectPage() {
        selectBox.getChildren().clear();

        StackPane nameCard = new StackPane();
        nameCard.setBackground(Ui.fill(Theme.cardBg, 14));
        nameCard.setPadding(new Insets(12, 12, 10, 12));
        nameCard.setMaxWidth(Double.MAX_VALUE);

        StackPane back = Ui.iconButton("arrow-left", 30, 16, "返回版本列表", this::exitSelectPage);
        selectIcon = new StackPane();
        selectIcon.setMinSize(30, 30);
        selectIcon.setPrefSize(30, 30);
        selectIcon.setMaxSize(30, 30);
        selectIcon.getChildren().add(Ui.image("Grass.png", 30, 30, true));

        selectNameField = new TextField();
        selectNameField.setPromptText(Lang.t("实例名称（必填）"));
        selectNameField.setFont(Theme.font(15));
        selectNameField.setStyle("-fx-background-color: transparent;"
                + "-fx-font-size: 15; -fx-font-weight: bold; -fx-padding: 2 4 2 4;"
                + "-fx-focus-color: transparent; -fx-faint-focus-color: transparent;");
        renameHint = Ui.label("", 11, Theme.gray2);
        renameHint.setVisible(false);
        restoreBtn = Ui.iconButton("rotate-ccw", 20, 11, "撤销更改（恢复默认名称）", () -> {
            if (selectVersion != null) setName(getSelectName());
        });
        restoreBtn.setVisible(false);
        HBox renameRow = new HBox(4, renameHint, restoreBtn);
        renameRow.setAlignment(Pos.CENTER_LEFT);
        VBox nameCol = new VBox(2, selectNameField, renameRow);
        HBox.setHgrow(nameCol, Priority.ALWAYS);
        HBox nameRow = new HBox(10, back, selectIcon, nameCol);
        nameRow.setAlignment(Pos.CENTER_LEFT);
        nameCard.getChildren().add(nameRow);

        hintBox = new VBox(8);
        hintBox.setVisible(false);
        hintBox.setManaged(false);

        loaderCardList.add(makeLoaderCard(Loaders.FORGE, "Forge", "Anvil.png", Loaders.FORGE, false));
        loaderCardList.add(makeLoaderCard(Loaders.NEOFORGE, "NeoForge", "NeoForge.png", Loaders.NEOFORGE, false));
        loaderCardList.add(makeLoaderCard(Loaders.FABRIC, "Fabric", "Fabric.png", Loaders.FABRIC, false));
        loaderCardList.add(makeLoaderCard(Loaders.LEGACYFABRIC, "LegacyFabric", "Fabric.png", Loaders.LEGACYFABRIC, false));
        loaderCardList.add(makeLoaderCard(Loaders.CLEANROOM, "Cleanroom（仅支持 1.12.2，点击下载安装器）", "Anvil.png", Loaders.CLEANROOM, true));
        loaderCardList.add(makeLoaderCard(Loaders.LABYMOD, "LabyMod（点击下载安装器）", "Egg.png", Loaders.LABYMOD, true));
        loaderCardList.add(makeLoaderCard(Loaders.FABRICAPI, "Fabric API", "Fabric.png", Loaders.FABRICAPI, false));
        loaderCardList.add(makeLoaderCard(Loaders.OPTIFINE, "OptiFine", "GrassPath.png", Loaders.OPTIFINE, false));
        loaderCardList.add(makeLoaderCard(Loaders.OPTIFABRIC, "OptiFabric", "OptiFabric.png", Loaders.OPTIFABRIC, false));
        loaderCardList.add(makeLoaderCard(Loaders.LITELOADER, "LiteLoader", "Egg.png", Loaders.LITELOADER, false));

        ensureStartLayer();

        selectNameField.setOnAction(e -> {
            if (inSelectPage && startButton != null && !startButton.isDisabled()) startInstallFromSelect();
        });
        selectNameField.textProperty().addListener((o, a, b) -> {
            if (!settingName) nameEdited = true;
            refreshRenameHint();
            updateStartButton();
        });

        VBox selectContent = new VBox(10);
        selectContent.getChildren().add(nameCard);
        selectContent.getChildren().add(hintBox);
        for (LoaderCard lc : loaderCardList) selectContent.getChildren().add(lc.card);
        selectContent.setPadding(new Insets(2, 2, 0, 2));
        selectBox.getChildren().add(selectContent);

        refreshAll();
    }

    private LoaderCard makeLoaderCard(String key, String title, String blockImg, String loaderKey, boolean installerOnly) {
        LoaderCard lc = new LoaderCard();
        lc.key = key;
        lc.title = title;
        lc.blockImg = blockImg;
        lc.loaderKey = loaderKey;
        lc.installerOnly = installerOnly;

        Ui.Card card = Ui.card(title);
        lc.card = card;
        card.setSpacing(0);
        card.setCollapsible(true);
        card.setCollapsed(true);
        card.header.setPadding(new Insets(0, 15, 0, 20));
        card.header.setMinHeight(40);
        card.header.setPrefHeight(40);
        card.header.setMaxHeight(40);
        Label t = card.titleLabel();
        // 标题列 112 对齐 长标题不截断
        t.setMinWidth(112);
        t.setMaxWidth(Region.USE_PREF_SIZE);
        lc.statusIcon = Ui.image(blockImg, 18, 18, true);
        lc.statusIcon.setVisible(false);
        lc.statusLabel = Ui.label("可以添加", 11.5, Theme.gray4);
        javafx.scene.control.Tooltip statusTip = new javafx.scene.control.Tooltip();
        statusTip.textProperty().bind(lc.statusLabel.textProperty());
        javafx.scene.control.Tooltip.install(lc.statusLabel, statusTip);
        lc.clearBtn = Ui.iconButton("x", 22, 11, "清除选择", () -> clearCard(lc));
        lc.clearBtn.setVisible(false);
        card.header.getChildren().add(1, lc.statusIcon);
        card.header.getChildren().add(2, lc.statusLabel);
        card.header.getChildren().add(4, lc.clearBtn);

        lc.list = new VBox(2);
        card.setContentPadding(new Insets(0, 12, 10, 12));
        card.add(lc.list);
        card.setLazyContent(() -> loadCardList(lc));
        return lc;
    }

    private void loadCardList(LoaderCard lc) {
        if (lc.versions != null) {
            rebuildList(lc);
            return;
        }
        lc.list.getChildren().setAll(loaderLoading(lc));
        prefetchOne(lc);
    }

    private Node loaderLoading(LoaderCard lc) {
        Ui.LoadCard card = new Ui.LoadCard(Lang.tf("正在获取 %s 版本列表", Lang.t(lc.title)), Lang.t("拉取版本清单…"));
        StackPane box = new StackPane(card);
        box.setPadding(new Insets(8, 0, 8, 0));
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    private void prefetchOne(LoaderCard lc) {
        if (lc.fetched) return;
        lc.fetched = true;
        final int seq = ++lc.requestSeq;
        String mc = selectVersion == null ? "" : selectVersion.id;
        Thread t = new Thread(() -> {
            try {
                java.util.List<String> v = Loaders.versions(lc.loaderKey, mc);
                javafx.application.Platform.runLater(() -> {
                    // 切走版本或又有新请求后丢弃旧结果
                    String now = selectVersion == null ? "" : selectVersion.id;
                    if (seq != lc.requestSeq || !now.equals(mc)) return;
                    lc.versions = v;
                    lc.error = null;
                    lc.fetched = true;
                    if (autoSelect(lc)) { refreshAll(); }
                    rebuildList(lc);
                    refreshAll();
                });
            } catch (Exception e) {
                javafx.application.Platform.runLater(() -> {
                    String now = selectVersion == null ? "" : selectVersion.id;
                    if (seq != lc.requestSeq || !now.equals(mc)) return;
                    lc.versions = null; // 下次展开时重试
                    lc.error = e.getMessage() == null ? Lang.t("获取失败") : Lang.t(e.getMessage());
                    lc.fetched = false;
                    lc.list.getChildren().setAll(Ui.hint(Lang.t(lc.title) + Lang.t(" 版本列表获取失败：") + Lang.t(lc.error), 2));
                    refreshAll();
                });
            }
        }, "TCL-Loader-" + lc.key);
        t.setDaemon(true);
        t.start();
    }

    private void prefetchAll() {
        for (LoaderCard lc : loaderCardList) prefetchOne(lc);
    }

    private void rebuildList(LoaderCard lc) {
        if (lc.list == null) return;
        lc.pageNo = 0;
        renderLoaderPage(lc);
    }

    private void renderLoaderPage(LoaderCard lc) {
        if (lc.list == null) return;
        lc.list.getChildren().clear();
        if (lc.versions == null) {
            lc.list.getChildren().add(loaderLoading(lc));
            return;
        }
        if (lc.versions.isEmpty()) {
            if (lc.error != null) {
                lc.list.getChildren().add(Ui.hint(Lang.t(lc.title) + Lang.t(" 版本列表获取失败：") + Lang.t(lc.error), 2));
            } else {
                lc.list.getChildren().add(Ui.hint(Lang.t("该 Minecraft 版本没有可用的 ") + Lang.t(lc.title), 1));
            }
            return;
        }
        final int pageSize = 10;
        int pages = Math.max(1, (lc.versions.size() + pageSize - 1) / pageSize);
        lc.pageNo = Math.max(0, Math.min(lc.pageNo, pages - 1));
        int from = lc.pageNo * pageSize;
        int to = Math.min(from + pageSize, lc.versions.size());
        for (int i = from; i < to; i++) {
            String v = lc.versions.get(i);
            String info = lc.installerOnly ? installerRowInfo(lc, v) : null;
            addVersionRow(lc, v, info, lc.list);
        }
        if (pages > 1) {
            lc.list.getChildren().add(Ui.pager(lc.pageNo, pages, lc.versions.size(), page -> {
                lc.pageNo = page;
                renderLoaderPage(lc);
            }));
        }
    }

    private String installerRowInfo(LoaderCard lc, String version) {
        if (Loaders.LABYMOD.equals(lc.loaderKey)) {
            return "snapshot".equals(version) ? "快照版（安装器）" : "正式版（安装器）";
        }
        return "GitHub Releases（安装器）";
    }

    private void addVersionRow(LoaderCard lc, String version, String info, VBox target) {
        boolean installerOnly = lc.installerOnly;
        Ui.ListItem row = new Ui.ListItem(Ui.image(lc.blockImg, 22, 22, true), version, info, 40);
        String chosen = sel.getOrDefault(lc.key, "");
        row.setSelected(version.equals(chosen));
        row.setOnMouseClicked(e -> {
            if (installerOnly) {
                downloadInstaller(lc, version);
            } else {
                String cur = sel.getOrDefault(lc.key, "");
                if (cur.equals(version)) clearCard(lc);
                else selectVersionFor(lc, version);
            }
        });
        target.getChildren().add(row);
    }

    private void selectVersionFor(LoaderCard lc, String version) {
        sel.put(lc.key, version);
        if (lc.card != null) lc.card.setCollapsed(true);
        refreshAll();
    }

    private void clearCard(LoaderCard lc) {
        sel.remove(lc.key);
        if (lc.card != null) lc.card.setCollapsed(true);
        refreshAll();
    }

    private boolean autoSelect(LoaderCard lc) {
        if (!Loaders.FABRICAPI.equals(lc.key) && !Loaders.OPTIFABRIC.equals(lc.key)) return false;
        if (lc.versions == null || lc.versions.isEmpty()) return false;
        boolean already = sel.containsKey(lc.key);
        if (already) return false;
        boolean pick = Loaders.FABRICAPI.equals(lc.key)
                ? !sel.getOrDefault(Loaders.FABRIC, "").isEmpty()
                : !sel.getOrDefault(Loaders.FABRIC, "").isEmpty() && !sel.getOrDefault(Loaders.OPTIFINE, "").isEmpty();
        if (!pick) return false;
        if (Loaders.OPTIFABRIC.equals(lc.key) && dropOf(selectVersion.id) >= 140 && dropOf(selectVersion.id) <= 150) return false;
        sel.put(lc.key, lc.versions.get(0));
        return true;
    }

    private void refreshAll() {
        String mc = selectVersion == null ? "" : selectVersion.id;
        int drop = dropOf(mc);
        for (LoaderCard lc : loaderCardList) {
            boolean vis = visibilityOf(lc, mc, drop);
            lc.card.setVisible(vis);
            lc.card.setManaged(vis);
            if (!vis) continue;
            String chosen = sel.getOrDefault(lc.key, "");
            if (lc.installerOnly) {
                collapse(lc.statusIcon, false);
                collapse(lc.statusLabel, false);
                collapse(lc.clearBtn, false);
                continue;
            }
            if (!chosen.isEmpty()) {
                collapse(lc.statusIcon, true);
                lc.statusLabel.setText(displayVersion(lc, chosen));
                lc.statusLabel.setTextFill(Theme.gray1);
                collapse(lc.clearBtn, true);
            } else {
                collapse(lc.statusIcon, false);
                String status = (lc.error != null) ? Lang.t(lc.error) : "可以添加";
                lc.statusLabel.setText(status);
                lc.statusLabel.setTextFill("获取失败".equals(status) || "无".equals(status) ? Theme.red : Theme.gray4);
                collapse(lc.clearBtn, false);
            }
            if (lc.error != null && lc.error.equals("无")) lc.card.setCollapsed(true);
        }
        refreshHints();
        autoName();
        updateStartButton();
        refreshSelectIcon();
    }

    private void refreshSelectIcon() {
        if (selectIcon == null) return;
        String img;
        if (!sel.getOrDefault(Loaders.FABRIC, "").isEmpty()) img = "Fabric.png";
        else if (!sel.getOrDefault(Loaders.FORGE, "").isEmpty()) img = "Anvil.png";
        else if (!sel.getOrDefault(Loaders.NEOFORGE, "").isEmpty()) img = "NeoForge.png";
        else if (!sel.getOrDefault(Loaders.LITELOADER, "").isEmpty()) img = "Egg.png";
        else if (!sel.getOrDefault(Loaders.OPTIFINE, "").isEmpty()) img = "GrassPath.png";
        else img = selectVersion != null ? selectVersion.icon() : "Grass.png";
        selectIcon.getChildren().setAll(Ui.image(img, 30, 30, true));
    }

    private boolean visibilityOf(LoaderCard lc, String mc, int drop) {
        switch (lc.key) {
            case Loaders.FORGE: return isStandard(mc);
            case Loaders.NEOFORGE: return gte(mc, "1.20.1");
            case Loaders.FABRIC: return drop > 130;
            case Loaders.LITELOADER: return !mc.isEmpty() && drop < 130;
            case Loaders.LEGACYFABRIC:
                // 无可用版本才折叠
                return !(lc.versions != null && lc.versions.isEmpty() && lc.error == null);
            case Loaders.FABRICAPI: return !sel.getOrDefault(Loaders.FABRIC, "").isEmpty();
            case Loaders.OPTIFABRIC:
                return !sel.getOrDefault(Loaders.FABRIC, "").isEmpty()
                        && !sel.getOrDefault(Loaders.OPTIFINE, "").isEmpty();
            default: return true;
        }
    }

    private String getSelectName() {
        if (selectVersion == null) return "";
        String name = selectVersion.id;
        String fabric = sel.getOrDefault(Loaders.FABRIC, "");
        String forge = sel.getOrDefault(Loaders.FORGE, "");
        String neoforge = sel.getOrDefault(Loaders.NEOFORGE, "");
        String lite = sel.getOrDefault(Loaders.LITELOADER, "");
        String optiFine = sel.getOrDefault(Loaders.OPTIFINE, "");
        if (!fabric.isEmpty()) name += "-Fabric " + fabric.split("\\+")[0];
        if (!forge.isEmpty()) name += "-Forge_" + forge;
        if (!neoforge.isEmpty()) name += "-NeoForge_" + neoforge.split("\\+")[0];
        if (!lite.isEmpty()) name += "-LiteLoader";
        if (!optiFine.isEmpty()) name += "-OptiFine_" + optiFine.replace(" ", "_");
        return name;
    }

    private void autoName() {
        if (nameEdited || selectVersion == null || selectNameField == null) {
            refreshRenameHint();
            return;
        }
        String composed = getSelectName();
        if (!composed.equals(selectNameField.getText())) setName(composed);
        else refreshRenameHint();
    }

    private void setName(String text) {
        settingName = true;
        try {
            selectNameField.setText(text);
        } finally {
            settingName = false;
        }
        nameEdited = false;
        refreshRenameHint();
        updateStartButton();
    }

    private void refreshRenameHint() {
        if (renameHint == null || selectVersion == null) return;
        String cur = selectNameField.getText() == null ? "" : selectNameField.getText();
        boolean show = nameEdited && !cur.isEmpty();
        renameHint.setText(show ? Lang.t("原名称：") + getSelectName() : "");
        renameHint.setVisible(show);
        restoreBtn.setVisible(show);
    }

    private String displayVersion(LoaderCard lc, String version) {
        return version;
    }

    private static void collapse(Node n, boolean on) {
        if (n == null) return;
        n.setVisible(on);
        n.setManaged(on);
    }

    private void updateStartButton() {
        if (startButton == null) return;
        boolean valid = selectNameField != null
                && selectNameField.getText() != null && !selectNameField.getText().trim().isEmpty();
        startButton.setDisable(!valid);
        startButton.setOpacity(valid ? 1 : 0.55);
    }

    private void refreshHints() {
        if (hintBox == null) return;
        hintBox.getChildren().clear();
        String fabric = sel.getOrDefault(Loaders.FABRIC, "");
        String optiFine = sel.getOrDefault(Loaders.OPTIFINE, "");
        String fabricApi = sel.getOrDefault(Loaders.FABRICAPI, "");
        String optiFabric = sel.getOrDefault(Loaders.OPTIFABRIC, "");
        int drop = dropOf(selectVersion == null ? "" : selectVersion.id);
        if (!fabric.isEmpty() && fabricApi.isEmpty()) {
            hintBox.getChildren().add(Ui.hint("如果不安装 Fabric API，大多数 Mod 都会无法使用！", 2));
        }
        if (!fabric.isEmpty() && !optiFine.isEmpty() && optiFabric.isEmpty()) {
            if (drop >= 140 && drop <= 150) {
                hintBox.getChildren().add(Ui.hint("安装结束后，请在 Mod 下载中搜索 OptiFabric Origins 并下载，否则 OptiFine 会无法使用！", 1));
            } else {
                hintBox.getChildren().add(Ui.hint("必须安装 OptiFabric 才能正常使用 OptiFine！", 2));
            }
        }
        if (drop >= 160 && !optiFine.isEmpty()
                && (!sel.getOrDefault(Loaders.FORGE, "").isEmpty() || !fabric.isEmpty())) {
            hintBox.getChildren().add(Ui.hint("OptiFine 与一部分 Mod 的兼容性不佳，请谨慎安装。", 1));
        }
        boolean show = !hintBox.getChildren().isEmpty();
        hintBox.setVisible(show);
        hintBox.setManaged(show);
    }

    private int dropOf(String id) {
        if (id == null || id.isEmpty()) return 0;
        String s = id.toLowerCase(java.util.Locale.ROOT);
        try {
            if (s.startsWith("1.")) {
                String rest = s.substring(2);
                int dot = rest.indexOf('.');
                String minor = dot >= 0 ? rest.substring(0, dot) : rest;
                int m = parseLeadInt(minor);
                return m * 10;
            }
            String[] p = s.split("[^0-9.]");
            for (String seg : p) {
                if (!seg.isEmpty()) {
                    int major = parseLeadInt(seg);
                    if (major >= 26) return major * 10;
                    break;
                }
            }
        } catch (Exception ignored) {
        }
        return 0;
    }

    private static int parseLeadInt(String s) {
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (c >= '0' && c <= '9') sb.append(c); else break;
        }
        return sb.length() == 0 ? 0 : Integer.parseInt(sb.toString());
    }

    private boolean isStandard(String id) {
        if (id == null) return false;
        if (id.matches("1\\.\\d.*")) return true;
        if (id.matches("[2-9]\\d\\..*")) return dropOf(id) >= 260;
        return false;
    }

    private boolean gte(String id, String other) {
        return dropOf(id) >= dropOf(other);
    }

    private void minecraftSelected(Data.McVersion v) {
        if (inSelectPage) return;
        ensureSelectPage();
        selectVersion = v;
        selectIcon.getChildren().setAll(Ui.image(v.icon(), 30, 30, true));
        setName(v.id);
        javafx.application.Platform.runLater(() -> {
            selectNameField.deselect();
            if (selectNameField.getText() != null) selectNameField.positionCaret(selectNameField.getText().length());
        });
        renameHint.setVisible(false);
        restoreBtn.setVisible(false);
        sel.clear();
        for (LoaderCard lc : loaderCardList) {
            lc.versions = null;
            lc.error = "获取中……";
            lc.fetched = false;
        }
        refreshAll();
        enterSelectPage();
        // 版本列表按展开的加载器逐个拉取，避免一次性预取十份清单把堆顶满
    }

    private void enterSelectPage() {
        if (inSelectPage) return;
        inSelectPage = true;
        vanillaBox.setVisible(true);
        vanillaBox.setManaged(true);
        selectBox.setVisible(true);
        selectBox.setManaged(true);
        vanillaBox.setOpacity(1);
        vanillaBox.setTranslateX(0);
        selectBox.setOpacity(0);
        selectBox.setTranslateX(40);
        if (contentScroll != null) contentScroll.setVvalue(0);
        // Same beats as the desktop reference: old page fades out in 70ms and
        // slides away in 90ms, new page fades in from 100ms and settles in 160ms.
        Timeline t = new Timeline(
                new KeyFrame(Duration.millis(10),
                        new KeyValue(vanillaBox.opacityProperty(), 1),
                        new KeyValue(vanillaBox.translateXProperty(), 0),
                        new KeyValue(selectBox.opacityProperty(), 0),
                        new KeyValue(selectBox.translateXProperty(), 40)),
                new KeyFrame(Duration.millis(80),
                        new KeyValue(vanillaBox.opacityProperty(), 0, Interpolator.LINEAR)),
                new KeyFrame(Duration.millis(100),
                        new KeyValue(vanillaBox.translateXProperty(), -50, Ui.fluentOut(5)),
                        new KeyValue(selectBox.opacityProperty(), 0),
                        new KeyValue(selectBox.translateXProperty(), 40)),
                new KeyFrame(Duration.millis(170),
                        new KeyValue(selectBox.opacityProperty(), 1, Interpolator.LINEAR)),
                new KeyFrame(Duration.millis(260),
                        new KeyValue(selectBox.translateXProperty(), 0, Ui.fluentOut(5))));
        t.setOnFinished(e -> {
            vanillaBox.setVisible(false);
            vanillaBox.setManaged(false);
        });
        t.play();
        showStartButton(true);
    }

    private void exitSelectPage() {
        if (!inSelectPage) return;
        inSelectPage = false;
        sel.clear();
        refreshAll();
        vanillaBox.setVisible(true);
        vanillaBox.setManaged(true);
        vanillaBox.setOpacity(0);
        vanillaBox.setTranslateX(-50);
        selectBox.setOpacity(1);
        selectBox.setTranslateX(0);
        if (contentScroll != null) contentScroll.setVvalue(0);
        Timeline t = new Timeline(
                new KeyFrame(Duration.millis(10),
                        new KeyValue(selectBox.opacityProperty(), 1),
                        new KeyValue(selectBox.translateXProperty(), 0),
                        new KeyValue(vanillaBox.opacityProperty(), 0),
                        new KeyValue(vanillaBox.translateXProperty(), -50)),
                new KeyFrame(Duration.millis(80),
                        new KeyValue(selectBox.opacityProperty(), 0, Interpolator.LINEAR)),
                new KeyFrame(Duration.millis(100),
                        new KeyValue(selectBox.translateXProperty(), 50, Ui.fluentOut(5)),
                        new KeyValue(vanillaBox.opacityProperty(), 0),
                        new KeyValue(vanillaBox.translateXProperty(), -50)),
                new KeyFrame(Duration.millis(170),
                        new KeyValue(vanillaBox.opacityProperty(), 1, Interpolator.LINEAR)),
                new KeyFrame(Duration.millis(260),
                        new KeyValue(vanillaBox.translateXProperty(), 0, Ui.fluentOut(5))));
        t.setOnFinished(e -> {
            selectBox.setVisible(false);
            selectBox.setManaged(false);
        });
        t.play();
        showStartButton(false);
    }

    private void startInstallFromSelect() {
        if (selectVersion == null || installing) return;
        String name = selectNameField.getText() == null ? "" : selectNameField.getText().trim();
        if (name.isEmpty()) {
            win.toast("实例名称不能为空", "", 2);
            return;
        }
        if (!validInstanceName(name)) {
            win.toast("实例名称不可用", "不能包含路径分隔符或系统保留字符，也不能使用保留名称。", 2);
            return;
        }
        if (java.nio.file.Files.exists(java.nio.file.Paths.get(data.gameDir, "versions", name))) {
            win.toast("实例已存在", "请换一个名称，避免覆盖已有的版本目录。", 2);
            return;
        }
        Inst inst = buildInst(name);
        Runnable begin = () -> {
            // guard against double click starting two install tasks
            if (installing) return;
            installing = true;
            Downloader.startInstall(win, inst, () -> installing = false);
            exitSelectPage();
        };
        int isolation = data.getInt("LaunchIsolation", 4);
        if (inst.hasLoader() && isolation == 0) {
            Dialogs.confirm(win, "版本隔离提示",
                    "你尚未开启版本隔离，多个 MC 版本会共用同一个 Mod 文件夹。\n"
                            + "因此，游戏可能会因为读取到与当前版本不符的 Mod 而崩溃。\n"
                            + "推荐先在 设置 → 启动选项 → 默认版本隔离 中开启版本隔离！",
                    begin);
            return;
        }
        begin.run();
    }

    private static boolean validInstanceName(String name) {
        if (name.length() > 64 || name.equals(".") || name.equals("..")) return false;
        if (name.matches(".*[\\\\/:*?\"<>|].*")) return false;
        if (name.endsWith(".") || name.endsWith(" ")) return false;
        String upper = name.toUpperCase(java.util.Locale.ROOT);
        return !upper.matches("CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9]");
    }

    private Inst buildInst(String name) {
        Inst inst = new Inst();
        inst.name = name;
        inst.vanillaId = selectVersion.id;
        inst.vanillaIcon = selectVersion.icon();
        inst.forge = sel.getOrDefault(Loaders.FORGE, "");
        inst.neoforge = sel.getOrDefault(Loaders.NEOFORGE, "");
        inst.fabric = sel.getOrDefault(Loaders.FABRIC, "");
        inst.legacyFabric = sel.getOrDefault(Loaders.LEGACYFABRIC, "");
        inst.liteLoader = sel.getOrDefault(Loaders.LITELOADER, "");
        inst.optiFine = sel.getOrDefault(Loaders.OPTIFINE, "");
        inst.fabricApi = sel.getOrDefault(Loaders.FABRICAPI, "");
        inst.optiFabric = sel.getOrDefault(Loaders.OPTIFABRIC, "");
        return inst;
    }

    private void downloadInstaller(LoaderCard lc, String version) {
        String url = Loaders.installerUrl(lc.loaderKey, version);
        if (url.isEmpty()) {
            win.toast("无法下载", Lang.tf("未找到 %s 的安装器地址", lc.title), 3);
            return;
        }
        String name = Loaders.installerName(lc.loaderKey, version);
        if (name.isEmpty()) name = lc.key.replaceAll("[^A-Za-z0-9._-]", "_") + "-" + version + ".jar";
        name = name.replaceAll("[\\\\/:*?\"<>|]", "_");
        if (name.isEmpty() || name.equals(".") || name.equals("..")) name = "installer.jar";
        java.nio.file.Path target = java.nio.file.Paths.get(data.gameDir, "TCL", "installers", name);
        String taskKey = target.toAbsolutePath().normalize().toString();
        if (!installerTasks.add(taskKey)) {
            win.toast("正在下载安装器", Lang.t(lc.title) + " · " + version, 0);
            return;
        }
        win.toast("正在下载安装器", Lang.t(lc.title) + " · " + version, 0);
        Thread t = new Thread(() -> {
            try {
                Downloader.downloadFileTo(null, url, target, lc.title + Lang.t(" 安装器"));
                javafx.application.Platform.runLater(() ->
                        win.toast("安装器已下载", Lang.t("已保存到 ") + target.getFileName(), 1));
            } catch (Exception e) {
                javafx.application.Platform.runLater(() ->
                        win.toast("下载失败", e.getMessage() == null ? "网络错误" : e.getMessage(), 3));
            } finally {
                installerTasks.remove(taskKey);
            }
        }, "TCL-Installer-" + lc.key);
        t.setDaemon(true);
        t.start();
    }

    private void showStartButton(boolean show) {
        if (startLayer == null || startButton == null) return;
        startLayer.setVisible(show);
        startButton.setVisible(show);
        startButton.setMouseTransparent(!show);
        if (!show) {
            Timeline out = new Timeline(new KeyFrame(Duration.millis(60),
                    new KeyValue(startButton.opacityProperty(), 0, Interpolator.LINEAR),
                    new KeyValue(startButton.scaleXProperty(), 0.9, Interpolator.LINEAR),
                    new KeyValue(startButton.scaleYProperty(), 0.9, Interpolator.LINEAR)));
            out.setOnFinished(e -> {
                if (!startLayer.isVisible()) startButton.setVisible(false);
            });
            out.play();
            return;
        }
        startButton.setOpacity(0);
        startButton.setScaleX(0.55);
        startButton.setScaleY(0.55);
        startButton.setTranslateY(26);
        Timeline t = new Timeline(
                new KeyFrame(Duration.millis(50),
                        new KeyValue(startButton.opacityProperty(), 0, Interpolator.LINEAR)),
                new KeyFrame(Duration.millis(130),
                        new KeyValue(startButton.opacityProperty(), 1, Interpolator.LINEAR)),
                new KeyFrame(Duration.millis(210),
                        new KeyValue(startButton.translateYProperty(), 0, Ui.fluentOut(5))),
                new KeyFrame(Duration.millis(330),
                        new KeyValue(startButton.scaleXProperty(), 1, Ui.EASE_OUT_BACK),
                        new KeyValue(startButton.scaleYProperty(), 1, Ui.EASE_OUT_BACK)));
        t.play();
    }

    private Node versionRow(Data.McVersion v, boolean pinned) {
        Node icon = Ui.image(v.icon(), 30, 30, true);
        String info = v.lore != null ? v.lore : v.time;
        Ui.ListItem row = new Ui.ListItem(icon, v.id, info, pinned ? 44 : 42);
        StackPane download = Ui.iconButton("download", 28, 15, "选择并配置安装", () -> minecraftSelected(v));
        download.addEventHandler(MouseEvent.MOUSE_CLICKED, e -> e.consume());
        row.addAction(download);
        row.setOnMouseClicked(e -> minecraftSelected(v));
        return row;
    }

    private static final int RESOURCE_PAGE_SIZE = 40;
    private static final String[] RECOMMENDED_VERSIONS = {"26.2", "26.1", "1.21.11", "1.21.8", "1.21.4", "1.21.1",
            "1.20.1", "1.19.2", "1.18.2", "1.16.5", "1.12.2", "1.7.10"};
    private static final String[][] MOD_TAGS = {
            {"全部", "", ""}, {"世界元素", "406", "worldgen"}, {"生物群系", "407", ""},
            {"维度", "410", ""}, {"矿物与资源", "408", ""}, {"天然结构", "409", ""},
            {"科技", "412", "technology"}, {"管道与物流", "415", ""}, {"自动化", "4843", ""},
            {"能源", "417", ""}, {"红石", "4558", ""}, {"食物与烹饪", "436", "food"},
            {"农业", "416", ""}, {"游戏机制", "", "game-mechanics"}, {"运输", "414", "transportation"},
            {"仓储", "420", ""}, {"魔法", "419", "magic"}, {"冒险", "422", "adventure"},
            {"装饰", "424", "decoration"}, {"生物", "411", "mobs"}, {"实用", "5191", "utility"},
            {"装备与工具", "434", "equipment"}, {"创造模式", "9026", ""}, {"性能优化", "6814", "optimization"},
            {"信息显示", "423", ""}, {"服务器", "435", "social"}, {"支持库", "421", "library"},
    };

    private Node resourceLoadingHost;

    private HBox hintError;
    private Label hintErrorText;

    private int resourcePage = 0;

    private void buildResources(VBox page, String category) {
        final String projectType = projectTypeOf(category);
        final int classId = classIdOf(category);
        final boolean isMod = category.equals("Mod");

        TextField search = Ui.field(Lang.tf("搜索 %s", Lang.t(category)));
        search.setMaxWidth(Double.MAX_VALUE);
        search.setMinWidth(0);
        Label nameLabel = Ui.label("名称", 13, Theme.text);
        Label srcLabel = Ui.label("来源", 13, Theme.text);
        ComboBox<String> sourceCombo;
        if ("世界".equals(category)) {
            sourceCombo = Ui.combo(new String[]{"CurseForge"}, 0);
        } else {
            sourceCombo = Ui.combo(new String[]{"全部", "CurseForge", "Modrinth"},
                    Math.max(0, Math.min(2, Data.get().getInt("ToolDownloadMod", 0))));
        }
        sourceCombo.setMaxWidth(Double.MAX_VALUE);

        Label verLabel = Ui.label("版本", 13, Theme.text);
        ComboBox<String> versionCombo = new ComboBox<>();
        versionCombo.setEditable(true);
        versionCombo.getItems().add(Lang.t("全部 (也可自行输入)"));
        Data.Instance cur = data.instance();
        if (cur != null) {
            String vanilla = cur.version;
            for (String sfx : new String[]{"-forge", "-fabric", "-neoforge", "-quilt", "-optifine"}) {
                int i = vanilla.toLowerCase(java.util.Locale.ROOT).indexOf(sfx);
                if (i > 0) vanilla = vanilla.substring(0, i);
            }
            if (!vanilla.isEmpty()) versionCombo.getItems().add(vanilla);
        }
        for (String v : RECOMMENDED_VERSIONS) versionCombo.getItems().add(v);
        versionCombo.getSelectionModel().select(0);
        versionCombo.setMaxWidth(Double.MAX_VALUE);
        versionCombo.setMinWidth(0);
        ComboBox<String> loaderCombo = Ui.combo(new String[]{"任意 Mod 加载器", "Forge", "NeoForge", "Fabric", "LiteLoader"}, 0);
        loaderCombo.setMaxWidth(Double.MAX_VALUE);
        Label tagLabel = Ui.label("类型", 13, Theme.text);
        ComboBox<String> tagCombo = Ui.combo(tagNames(category), 0);
        tagCombo.setMaxWidth(Double.MAX_VALUE);

        for (Label l : new Label[]{nameLabel, srcLabel, verLabel, tagLabel}) {
            l.setMinWidth(Region.USE_PREF_SIZE);
            GridPane.setMargin(l, new Insets(0, 18, 0, 0));
        }

        GridPane filters = new GridPane();
        filters.setVgap(9);
        ColumnConstraints cLabel = new ColumnConstraints();
        ColumnConstraints cWide = new ColumnConstraints();
        cWide.setHgrow(Priority.ALWAYS);
        cWide.setFillWidth(true);
        ColumnConstraints cLoader = new ColumnConstraints();
        if (isMod) {
            cLoader.setHgrow(Priority.ALWAYS);
            cLoader.setFillWidth(true);
        }
        ColumnConstraints cLabel2 = new ColumnConstraints();
        ColumnConstraints cCombo = new ColumnConstraints();
        cCombo.setPrefWidth(130);
        cCombo.setMinWidth(110);
        filters.getColumnConstraints().addAll(cLabel, cWide, cLoader, cLabel2, cCombo);

        filters.add(nameLabel, 0, 0);
        filters.add(search, 1, 0, 2, 1);
        filters.add(srcLabel, 3, 0);
        filters.add(sourceCombo, 4, 0);
        filters.add(verLabel, 0, 1);
        filters.add(versionCombo, 1, 1);
        if (isMod) filters.add(loaderCombo, 2, 1);
        filters.add(tagLabel, 3, 1);
        filters.add(tagCombo, 4, 1);

        Runnable updateLoaderVisibility = () -> {
            String v = versionCombo.getEditor().getText() == null ? "" : versionCombo.getEditor().getText().trim();
            boolean show = isMod && (v.contains(".") || v.contains("w"));
            loaderCombo.setVisible(show);
            loaderCombo.setManaged(show);
            GridPane.setColumnSpan(versionCombo, show ? 1 : 2);
        };
        versionCombo.getEditor().textProperty().addListener((o, a, b) -> updateLoaderVisibility.run());
        updateLoaderVisibility.run();

        final Label status = Ui.label("", 12, Theme.gray2);
        status.setVisible(false);
        status.setManaged(false);
        hintError = Ui.hint("", 1);
        // hint 子节点 图标 文字
        hintErrorText = (Label) hintError.getChildren().get(1);
        hintError.setVisible(false);
        hintError.setManaged(false);
        Ui.LoadCard firstLoad = new Ui.LoadCard(Lang.tf("正在加载 %s 列表", Lang.t(category)), "请求资源列表…");
        StackPane firstLoadBox = new StackPane(firstLoad);
        firstLoadBox.setPadding(new Insets(8, 0, 12, 0));
        firstLoadBox.setAlignment(Pos.CENTER_LEFT);
        resourceLoadingHost = firstLoadBox;
        page.getChildren().addAll(hintError, resourceLoadingHost, status);

        Ui.Card card = Ui.card(Lang.tf("%s 资源", Lang.t(category)));
        card.setSpacing(0);
        card.setContentPadding(new Insets(4, 12, 10, 12));
        final VBox rows = new VBox(0);
        card.add(rows);
        page.getChildren().add(card);

        HBox pager = new HBox(10);
        pager.setAlignment(Pos.CENTER);
        StackPane prev = Ui.iconButton("chevron-left", 28, 16, "上一页", null);
        Label pageLab = Ui.label("1", 15, Theme.accent);
        StackPane next = Ui.iconButton("chevron-right", 28, 16, "下一页", null);
        pager.getChildren().addAll(prev, pageLab, next);
        Ui.Card pageCard = Ui.card(null);
        pageCard.setContentPadding(new Insets(7, 12, 7, 12));
        pageCard.add(pager);
        pageCard.setMaxWidth(Region.USE_PREF_SIZE);
        HBox pagerRow = new HBox(pageCard);
        pagerRow.setAlignment(Pos.CENTER);
        page.getChildren().add(pagerRow);
        VBox.setMargin(pagerRow, new Insets(15, 0, 12, 0));

        final Runnable[] fetchRef = new Runnable[1];
        Runnable searchAction = () -> {
            resourcePage = 0;
            fetchRef[0].run();
        };
        sourceCombo.setOnAction(e -> {
            // 一个 ComboBox 只挂一个回调
            Data.get().set("ToolDownloadMod", sourceCombo.getSelectionModel().getSelectedIndex());
            searchAction.run();
        });
        tagCombo.setOnAction(e -> searchAction.run());
        loaderCombo.setOnAction(e -> {
            updateLoaderVisibility.run();
            searchAction.run();
        });
        search.setOnAction(e -> searchAction.run());
        versionCombo.setOnAction(e -> updateLoaderVisibility.run());

        prev.setOnMouseClicked(e -> {
            if (resourcePage > 0) {
                resourcePage--;
                fetchRef[0].run();
            }
        });
        next.setOnMouseClicked(e -> {
            resourcePage++;
            fetchRef[0].run();
        });

        fetchRef[0] = () -> fetchResources(search.getText(), category, projectType, classId,
                sourceCombo, versionCombo, loaderCombo, tagCombo, status, rows, pageLab, prev, next);
        HBox actions = new HBox(10);
        StackPane searchBtn = Ui.button("搜索", Ui.BTN_HIGHLIGHT, searchAction);
        StackPane resetBtn = Ui.button("重置条件", Ui.BTN_NORMAL, () -> {
            search.setText("");
            versionCombo.getEditor().setText(Lang.t("全部 (也可自行输入)"));
            versionCombo.getSelectionModel().select(0);
            sourceCombo.getSelectionModel().select(0);
            tagCombo.getSelectionModel().select(0);
            loaderCombo.getSelectionModel().select(0);
            updateLoaderVisibility.run();
            searchAction.run();
        });
        searchBtn.setMinWidth(140);
        resetBtn.setMinWidth(140);
        actions.getChildren().addAll(searchBtn, resetBtn);
        if ("整合包".equals(category)) {
            actions.getChildren().add(
                    Ui.button("安装已有整合包", Ui.BTN_NORMAL, () -> PageInstance.importModpack(win)));
        }
        Ui.Card searchCard = Ui.card(Lang.tf("搜索 %s", Lang.t(category)));
        searchCard.setContentPadding(new Insets(2, 15, 12, 15));
        VBox searchBody = new VBox(10, filters, actions);
        searchBody.setMaxWidth(Double.MAX_VALUE);
        searchCard.add(searchBody);
        page.getChildren().add(0, searchCard);
        VBox.setMargin(searchCard, new Insets(0, 0, 12, 0));
        javafx.application.Platform.runLater(() -> {
            if (!"download".equals(win.currentKey) || !category.equals(data.downloadCategory)) return;
            fetchRef[0].run();
        });
        if (ZhEngine.chineseUi() && !ZhEngine.installed()) {
            javafx.application.Platform.runLater(() -> ZhEngineInstaller.promptIfMissing(win));
        }
    }

    private String[] tagNames(String category) {
        if (!category.equals("Mod")) return new String[]{"全部"};
        String[] names = new String[MOD_TAGS.length];
        for (int i = 0; i < MOD_TAGS.length; i++) names[i] = MOD_TAGS[i][0];
        return names;
    }

    private int classIdOf(String category) {
        return switch (category) {
            case "整合包" -> CurseForge.CLASS_MODPACK;
            case "数据包" -> CurseForge.CLASS_DATAPACK;
            case "资源包" -> CurseForge.CLASS_RESOURCEPACK;
            case "光影包" -> CurseForge.CLASS_SHADER;
            case "世界" -> CurseForge.CLASS_WORLD;
            default -> CurseForge.CLASS_MOD;
        };
    }

    // 仅最新请求可写界面
    private int resourceRequestGen;
    // 分类页来回切换时先显示上次结果，避免重复请求和空白卡片。
    private static final java.util.Map<String, java.util.List<Resource>> RESOURCE_CACHE =
            java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<String, java.util.List<Resource>> eldest) {
                    return size() > 24;
                }
            });
    // 资源搜索串行执行：快速切换分类时旧请求先退出，避免多个搜索同时占满 HTTP 池和堆
    private static final java.util.concurrent.ExecutorService RESOURCE_EXECUTOR =
            java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "TCL-Resource-Search");
                t.setDaemon(true);
                return t;
            });
    private static final java.util.concurrent.atomic.AtomicInteger RESOURCE_SEQ =
            new java.util.concurrent.atomic.AtomicInteger();
    private static final java.util.concurrent.Semaphore RESOURCE_NET =
            new java.util.concurrent.Semaphore(2);
    private static volatile long CURSEFORGE_RETRY_AT;
    private static volatile Thread RESOURCE_ACTIVE;
    private volatile Thread pageWorker;

    @Override
    public void onHide() {
        resourceRequestGen++;
        Thread w = pageWorker;
        if (w != null) w.interrupt();
    }

    static void clearResourceCache(String category) {
        synchronized (RESOURCE_CACHE) {
            RESOURCE_CACHE.keySet().removeIf(k -> k.startsWith(category + "|"));
        }
    }

    static void clearAllResourceCache() {
        synchronized (RESOURCE_CACHE) {
            RESOURCE_CACHE.clear();
        }
    }

    private static java.util.List<Resource> cacheGet(String key) {
        java.util.List<Resource> list = RESOURCE_CACHE.get(key);
        return list == null ? null : new java.util.ArrayList<>(list);
    }

    private static void cachePut(String key, java.util.List<Resource> list) {
        if (list == null || list.isEmpty()) return;
        RESOURCE_CACHE.put(key, new java.util.ArrayList<>(list));
    }

    private static String cacheKey(String category, String query, String source, int page,
                                   String version, String loader, int tag) {
        return category + "|" + query + "|" + source + "|" + page + "|" + version + "|" + loader + "|" + tag;
    }

    private void fetchResources(String q, String category, String projectType, int classId,
                                ComboBox<String> sourceCombo, ComboBox<String> versionCombo,
                                ComboBox<String> loaderCombo, ComboBox<String> tagCombo,
                                Label status, VBox rows, Label pageLab, StackPane prev, StackPane next) {
        String source = sourceCombo.getValue();
        final String query = q == null ? "" : q.trim();
        String version = versionCombo.getEditor().getText() == null ? "" : versionCombo.getEditor().getText().trim();
        boolean versionValid = !version.isEmpty() && !version.startsWith("全部")
                && (version.contains(".") || version.contains("w"));
        int tagIdx = tagCombo.getSelectionModel().getSelectedIndex();
        String[][] tagSet = category.equals("Mod") ? MOD_TAGS : null;
        String mrCategory = tagSet != null && tagIdx > 0 ? tagSet[tagIdx][2] : "";
        int cfCategoryId = 0;
        if (tagSet != null && tagIdx > 0 && !tagSet[tagIdx][1].isEmpty()) {
            try {
                cfCategoryId = Integer.parseInt(tagSet[tagIdx][1]);
            } catch (Exception ignored) {
            }
        }
        final int fCfCategoryId = cfCategoryId;
        String loader = loaderCombo.isVisible() && loaderCombo.getSelectionModel().getSelectedIndex() > 0
                ? loaderCombo.getValue().toLowerCase(java.util.Locale.ROOT) : null;
        int offset = resourcePage * RESOURCE_PAGE_SIZE;
        boolean wantMr = !source.equals("CurseForge");
        boolean wantCf = !source.equals("Modrinth")
                && (source.equals("CurseForge") || System.currentTimeMillis() >= CURSEFORGE_RETRY_AT);
        final String cacheId = cacheKey(category, query + "|" + projectType + "|" + classId,
                source, resourcePage, version, loader == null ? "" : loader, tagIdx);
        final java.util.List<Resource> cached = cacheGet(cacheId);
        final boolean cacheHit = cached != null && !cached.isEmpty();
        final boolean slowWorld = "世界".equals(category) && CurseForge.apiKey().isEmpty();
        if (slowWorld && !cacheHit) status.setText(Lang.t("正在从 CurseForge 加载世界资源…"));
        if (!"download".equals(win.currentKey) || !category.equals(data.downloadCategory)) {
            return;
        }
        if (resourceLoadingHost != null && resourceLoadingHost.getParent() instanceof javafx.scene.layout.Pane host) {
            host.getChildren().remove(resourceLoadingHost);
        }
        final int gen = ++resourceRequestGen;
        Ui.LoadCard searchLoad = new Ui.LoadCard(
                cacheHit ? Lang.t("正在恢复列表")
                        : (resourcePage == 0 ? Lang.t("正在搜索") : Lang.tf("正在加载第 %d 页", resourcePage + 1)),
                source.equals("全部") ? "Modrinth · CurseForge" : source);
        rows.getChildren().setAll(searchLoad);
        final javafx.animation.PauseTransition[] watch = new javafx.animation.PauseTransition[1];
        watch[0] = new javafx.animation.PauseTransition(javafx.util.Duration.seconds(8));
        watch[0].setOnFinished(e -> {
            if (gen != resourceRequestGen) return;
            if (rows.getChildren().size() == 1 && rows.getChildren().get(0) == searchLoad) {
                status.setVisible(true);
                status.setManaged(true);
                status.setText(Lang.t("请求超时，请检查网络后重试。"));
                rows.getChildren().setAll(Ui.label(Lang.t("暂时没有拿到资源列表"), 12.5, Theme.gray2));
                prev.setDisable(resourcePage <= 0);
                next.setDisable(true);
            }
        });
        watch[0].play();
        javafx.application.Platform.runLater(() -> searchLoad.setStage(
                source.equals("全部") ? Lang.t("并发请求 Modrinth 与 CurseForge…")
                        : Lang.t("请求 ") + source + "…"));
        // 请求期间禁用翻页
        prev.setDisable(true);
        next.setDisable(true);
        final int requestSeq = RESOURCE_SEQ.incrementAndGet();
        Thread previous = RESOURCE_ACTIVE;
        if (previous != null) previous.interrupt();
        RESOURCE_EXECUTOR.execute(() -> {
            if (requestSeq != RESOURCE_SEQ.get()) return;
            pageWorker = Thread.currentThread();
            RESOURCE_ACTIVE = pageWorker;
            try {
            final ZhEngine.Plan plan = ZhEngine.plan(query, projectType);
            final boolean needsEngine = plan == null && ZhEngine.chineseUi()
                    && !ZhEngine.installed() && ZhEngine.hasHan(query);
            // 没装引擎时中文原样发给 CurseForge/Modrinth 只会得到空列表，先显示热门内容并提示下载。
            final String apiQuery = plan == null ? (needsEngine ? "" : query) : plan.englishQuery;
            List<Resource> list = java.util.Collections.synchronizedList(new ArrayList<>());
            if (cacheHit) list.addAll(cached);
            String[] err = new String[2];
            java.util.concurrent.CountDownLatch latch =
                    new java.util.concurrent.CountDownLatch(cacheHit ? 0 : (wantMr ? 1 : 0) + (wantCf ? 1 : 0));
            java.util.concurrent.CountDownLatch first =
                    new java.util.concurrent.CountDownLatch(cacheHit ? 0 : 1);
            java.util.concurrent.atomic.AtomicBoolean mrDone = new java.util.concurrent.atomic.AtomicBoolean(cacheHit);
            java.util.concurrent.atomic.AtomicBoolean cfDone = new java.util.concurrent.atomic.AtomicBoolean(cacheHit);

            if (!cacheHit && wantMr) {
                Http.pool().execute(() -> {
                    boolean permit = false;
                    try {
                        if (requestSeq != RESOURCE_SEQ.get()) return;
                        permit = RESOURCE_NET.tryAcquire(6, java.util.concurrent.TimeUnit.SECONDS);
                        if (!permit) {
                            err[0] = "请求超时";
                            return;
                        }
                        List<String> versions = versionValid ? List.of(version) : null;
                        List<String> loaders = loader == null ? null : List.of(loader);
                        List<Resource> got = new ArrayList<>();
                        boolean canPin = plan != null && offset == 0
                                && loader == null && !versionValid && mrCategory.isEmpty();
                        if (canPin) {
                            try {
                                java.util.LinkedHashSet<String> slugs = new java.util.LinkedHashSet<>();
                                for (ZhEngine.Project p : plan.direct) {
                                    if (p.slug != null && !p.slug.isEmpty()) slugs.add(p.slug);
                                }
                                if (!slugs.isEmpty()) {
                                    java.util.Map<String, java.util.Map<String, Object>> bySlug =
                                            new java.util.HashMap<>();
                                    for (Object o : Modrinth.projectsInfo(new ArrayList<>(slugs))) {
                                        java.util.Map<String, Object> m = Json.obj(o);
                                        bySlug.put(Json.str(m, "slug", ""), m);
                                    }
                                    for (ZhEngine.Project p : plan.direct) {
                                        java.util.Map<String, Object> m = bySlug.get(p.slug);
                                        if (m != null) got.add(mrProject(m, p));
                                    }
                                }
                            } catch (Exception ignored) {
                            }
                        }
                        for (Object h : Modrinth.search(apiQuery, projectType, RESOURCE_PAGE_SIZE, versions, loaders,
                                mrCategory, offset, apiQuery.isEmpty() ? "downloads" : "relevance")) {
                            got.add(mrResource(h, projectType));
                        }
                        list.addAll(got);
                    } catch (Exception e) {
                        err[0] = e.getMessage() == null ? "网络错误" : e.getMessage();
                    } finally {
                        if (permit) RESOURCE_NET.release();
                        mrDone.set(true);
                        first.countDown();
                        latch.countDown();
                    }
                });
            }
            if (!cacheHit && wantCf) {
                Http.pool().execute(() -> {
                    boolean permit = false;
                    try {
                        if (requestSeq != RESOURCE_SEQ.get()) return;
                        permit = RESOURCE_NET.tryAcquire(6, java.util.concurrent.TimeUnit.SECONDS);
                        if (!permit) {
                            err[1] = "请求超时";
                            return;
                        }
                        List<Resource> got = new ArrayList<>();
                        int cfLoader = loader == null ? -1 : switch (loader) {
                            case "forge" -> 1;
                            case "fabric" -> 4;
                            case "liteloader" -> 3;
                            case "neoforge" -> 6;
                            default -> -1;
                        };
                        for (CurseForge.Project p : CurseForge.search(apiQuery, classId, RESOURCE_PAGE_SIZE,
                                fCfCategoryId, offset, versionValid ? version : "", cfLoader)) {
                            Resource r = new Resource();
                            r.name = p.name;
                            r.slug = p.slug;
                            r.icon = p.icon;
                            r.desc = p.summary;
                            r.projectType = projectType;
                            r.platform = "curseforge";
                            r.website = p.website;
                            r.cfId = p.id;
                            r.downloads = (int) Math.min(Integer.MAX_VALUE, p.downloads);
                            got.add(r);
                        }
                        list.addAll(got);
                    } catch (Exception e) {
                        err[1] = e.getMessage() == null ? "网络错误" : e.getMessage();
                        CURSEFORGE_RETRY_AT = System.currentTimeMillis() + 30_000L;
                    } finally {
                        if (permit) RESOURCE_NET.release();
                        cfDone.set(true);
                        first.countDown();
                        latch.countDown();
                    }
                });
            }
            try {
                // 首个源返回后只给另一源短暂合并窗口，慢源不再拖住整页结果。
                // 世界分类只有 CurseForge，公共镜像冷请求约 20 秒，必须单独放宽等待。
                if (!first.await(slowWorld ? 24 : 8, java.util.concurrent.TimeUnit.SECONDS)) {
                    latch.await(4, java.util.concurrent.TimeUnit.SECONDS);
                } else if (list.isEmpty()) {
                    latch.await(6, java.util.concurrent.TimeUnit.SECONDS);
                } else {
                    latch.await(500, java.util.concurrent.TimeUnit.MILLISECONDS);
                }
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            }
            if (!cacheHit && wantMr && !mrDone.get()) err[0] = "请求超时";
            if (!cacheHit && wantCf && !cfDone.get()) err[1] = "请求超时";
            final String[] viewErrors = new String[]{null, null};
            final int[] renderedCount = {-1};
            final String[] renderedErrors = new String[]{null, null};
            Runnable render = () -> {
                String mrError = viewErrors[0];
                String cfError = viewErrors[1];
                int rawSize;
                synchronized (list) {
                    rawSize = list.size();
                }
                if (rawSize == renderedCount[0]
                        && java.util.Objects.equals(mrError, renderedErrors[0])
                        && java.util.Objects.equals(cfError, renderedErrors[1])) {
                    return;
                }
                renderedCount[0] = rawSize;
                renderedErrors[0] = mrError;
                renderedErrors[1] = cfError;
                List<Resource> merged;
                synchronized (list) {
                    merged = new ArrayList<>(list);
                }
                merged.sort((a, b) -> {
                    int sa = plan == null ? 0 : plan.score(a.slug, a.name);
                    int sb = plan == null ? 0 : plan.score(b.slug, b.name);
                    if (sa != sb) return Integer.compare(sb, sa);
                    return Long.compare(b.downloads, a.downloads);
                });
                List<Resource> unique = new ArrayList<>(merged.size());
                java.util.Set<String> seen = new java.util.HashSet<>();
                java.util.Set<String> seenTitle = new java.util.HashSet<>();
                for (Resource r : merged) {
                    String key = r.platform + ":" + (r.cfId > 0 ? r.cfId : r.slug);
                    String titleKey = ZhEngine.normKey(r.name);
                    if (!seen.add(key)) continue;
                    if (!titleKey.isEmpty() && !seenTitle.add(titleKey)) continue;
                    unique.add(r);
                }
                final List<Resource> fList = unique;
                if (ZhEngine.chineseUi() && ZhEngine.installed()) {
                    for (Resource r : fList) {
                        String zh = plan != null ? plan.displayName(r.slug, r.name)
                                : ZhEngine.zhName(r.slug, r.name);
                        if (!zh.isEmpty()) r.zhName = zh;
                    }
                }
                String fMrError = mrError;
                String fCfError = cfError;
                String fError = mrError != null ? mrError : cfError;
                boolean hasMore = rawSize >= RESOURCE_PAGE_SIZE;
                final List<Resource> fUnique = unique;
                if (!cacheHit) cachePut(cacheId, fUnique);
                javafx.application.Platform.runLater(() -> {
                    if (watch[0] != null) watch[0].stop();
                    if (gen != resourceRequestGen
                            || !"download".equals(win.currentKey)
                            || !category.equals(data.downloadCategory)) return;
                    String partial = null;
                    // 单源超时不再占据整块提示；有结果时优先保证列表可读、可操作。
                    if (hintError != null) {
                        boolean show = partial != null;
                        if (show && hintErrorText != null) hintErrorText.setText(Lang.t(partial));
                        hintError.setVisible(show);
                        hintError.setManaged(show);
                        VBox.setMargin(hintError, new Insets(0, 0, show ? 12 : 0, 0));
                    }
                    if (fList.isEmpty()) {
                        // fError 查表回退
                        status.setText(needsEngine ? Lang.t("中文搜索需要中文引擎")
                                : slowWorld && fError != null
                                ? Lang.t("CurseForge 公共镜像超时，可在设置 → 网络填写 API Key 后重试。")
                                : fError == null
                                ? Lang.t(resourcePage == 0 ? "该分类暂无资源" : "没有更多结果")
                                : Lang.tf("无法获取%s列表：", Lang.t(category)) + Lang.t(fError));
                        String empty = needsEngine ? Lang.t("请先下载中文引擎，或改用英文关键词。")
                                : slowWorld && fError != null ? Lang.t("公共镜像较慢，请重试或配置 API Key。")
                                : fError != null ? Lang.t(fError)
                                : plan != null ? Lang.t("中文引擎未找到匹配，试试英文名或换个说法。")
                                : Lang.t("换个关键词或放宽筛选试试。");
                        rows.getChildren().setAll(Ui.label(empty, 12.5, Theme.gray2));
                        prev.setDisable(resourcePage <= 0);
                        next.setDisable(true);
                        pageLab.setText(String.valueOf(resourcePage + 1));
                        return;
                    }
                    status.setText(needsEngine
                            ? Lang.t("中文引擎未安装，已显示热门内容。")
                            : (query.isEmpty()
                            ? Lang.tf("%s · 按下载量", Lang.t(category))
                            : "「" + query + "」" + (plan == null ? "" : " · " + Lang.t("中文引擎")))
                            + Lang.tf(" · 第 %d 页（%d）", resourcePage + 1, fList.size()));
                    List<Node> rowNodes = new ArrayList<>(fList.size());
                    for (Resource r : fList) rowNodes.add(resourceRow(r));
                    rows.getChildren().setAll(rowNodes);
                    prev.setDisable(resourcePage <= 0);
                    next.setDisable(!hasMore);
                    pageLab.setText(String.valueOf(resourcePage + 1));
                });
            };
            viewErrors[0] = err[0];
            viewErrors[1] = err[1];
            render.run();
            if (latch.getCount() > 0) {
                try {
                    latch.await(8, java.util.concurrent.TimeUnit.SECONDS);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                }
                if (!cacheHit && wantMr && !mrDone.get()) viewErrors[0] = "请求超时";
                if (!cacheHit && wantCf && !cfDone.get()) viewErrors[1] = "请求超时";
                render.run();
            }
            } finally {
                if (pageWorker == Thread.currentThread()) pageWorker = null;
                if (RESOURCE_ACTIVE == Thread.currentThread()) RESOURCE_ACTIVE = null;
            }
        });
    }

    private Resource mrProject(java.util.Map<String, Object> m, ZhEngine.Project p) {
        Resource r = new Resource();
        r.pid = Json.str(m, "id", "");
        r.slug = Json.str(m, "slug", p.slug);
        r.name = Json.str(m, "title", p.en);
        r.icon = Json.str(m, "icon_url", "");
        r.desc = Json.str(m, "description", "");
        r.downloads = (int) Json.num(m, "downloads", 0);
        r.projectType = Json.str(m, "project_type", p.type);
        r.platform = "modrinth";
        r.zhName = p.zh;
        for (Object c : Json.arr(m.get("categories"))) {
            String cat = String.valueOf(c).toLowerCase(java.util.Locale.ROOT);
            if ((cat.equals("fabric") || cat.equals("forge") || cat.equals("quilt") || cat.equals("neoforge"))
                    && !r.loaders.contains(cat)) {
                r.loaders.add(cat);
            }
        }
        return r;
    }

    private Resource mrResource(Object h, String projectType) {
        java.util.Map<String, Object> m = Json.obj(h);
        Resource r = new Resource();
        r.pid = Json.str(m, "project_id", "");
        r.name = Json.str(m, "title", Json.str(m, "slug", "?"));
        r.slug = Json.str(m, "slug", "");
        r.icon = Json.str(m, "icon_url", "");
        r.desc = Json.str(m, "short_description", Json.str(m, "description", ""));
        r.downloads = (int) Json.num(m, "downloads", 0);
        r.projectType = projectType;
        for (Object c : Json.arr(m.get("categories"))) {
            String cat = String.valueOf(c).toLowerCase(java.util.Locale.ROOT);
            if ((cat.equals("fabric") || cat.equals("forge") || cat.equals("quilt") || cat.equals("neoforge"))
                    && !r.loaders.contains(cat)) {
                r.loaders.add(cat);
            }
        }
        return r;
    }

    private static String displayName(Resource r) {
        if (!ZhEngine.installed() || r.zhName == null || r.zhName.isEmpty()) return r.name;
        return r.zhName;
    }

    private Node resourceRow(Resource r) {
        Node icon = iconNode(r, 30);
        String title = displayName(r);
        String sub = r.desc.isEmpty() ? Lang.tf("下载量 %s", r.downloads) : r.desc;
        if (!title.equals(r.name)) sub = r.name + " · " + sub;
        Ui.ListItem row = new Ui.ListItem(icon, title, sub, 46);
        row.setOnMouseClicked(e -> openDetail(r, r.platform));
        return row;
    }

    private void openDetail(Resource r, String platform) {
        ResourceInfo info = new ResourceInfo();
        info.platform = platform;
        info.projectId = platform.equals("curseforge")
                ? String.valueOf(r.cfId)
                : (r.pid.isEmpty() ? r.slug : r.pid);
        info.slug = r.slug;
        info.name = displayName(r);
        info.desc = r.desc;
        info.icon = r.icon;
        info.website = r.website;
        info.downloads = r.downloads;
        info.projectType = r.projectType;
        info.resourceType = r.projectType;
        info.loaders.addAll(r.loaders);
        Data.Instance ins = data.instance();
        if (ins != null) {
            info.targetVersion = ins.version == null ? "" : ins.version;
            String loaderKey = ins.loader == null ? "" : ins.loader.toLowerCase(java.util.Locale.ROOT);
            if (loaderKey.equals("forge") || loaderKey.equals("fabric")
                    || loaderKey.equals("quilt") || loaderKey.equals("neoforge")) {
                info.targetLoader = loaderKey;
            }
        }
        win.openResourceDetail(info);
    }

    private Node iconNode(Resource r, int size) {
        String url = r.icon == null ? "" : r.icon.trim();
        if (!url.startsWith("http")) {
            return Ui.image(url.isEmpty() ? "NoIcon.png" : url, size, size, true);
        }
        // 远程图走 RemoteImages
        StackPane box = new StackPane();
        box.setPrefSize(size, size);
        box.setMinSize(size, size);
        box.setMaxSize(size, size);
        box.setBackground(Ui.fill(Theme.halfWhite, 6));

        javafx.scene.image.Image cached = RemoteImages.cached(url, size);
        if (cached != null) {
            box.getChildren().add(imageView(cached, size));
            return box;
        }
        box.getChildren().add(Ui.image("NoIcon.png", size, size, true));
        RemoteImages.load(url, size, img -> {
            if (img != null) box.getChildren().setAll(imageView(img, size));
        });
        return box;
    }

    private static javafx.scene.image.ImageView imageView(javafx.scene.image.Image img, double size) {
        javafx.scene.image.ImageView iv = new javafx.scene.image.ImageView(img);
        iv.setFitWidth(size);
        iv.setFitHeight(size);
        iv.setPreserveRatio(true);
        iv.setSmooth(true);
        return iv;
    }

    private void buildFavorites(VBox page) {
        if (data.favorites.isEmpty()) {
            Ui.Card card = Ui.card("资源收藏夹");
            VBox box = new VBox(10);
            box.setAlignment(Pos.CENTER);
            box.setPadding(new Insets(46, 20, 46, 20));
            box.getChildren().addAll(
                    Theme.icon("heart", 38, Theme.gray4),
                    Ui.bold("收藏夹是空的", 18, Theme.text),
                    Ui.label("在资源详情页点击收藏，之后就能在这里快速找到。", 12.5, Theme.gray2));
            card.add(box);
            page.getChildren().add(card);
            return;
        }
        Ui.Card card = Ui.card(Lang.t("资源收藏夹 · ") + data.favorites.size());
        card.setSpacing(0);
        card.setContentPadding(new Insets(4, 12, 10, 12));
        for (Data.Favorite f : new ArrayList<>(data.favorites)) card.add(favoriteRow(f));
        page.getChildren().add(card);
    }

    private Node favoriteRow(Data.Favorite f) {
        Resource r = new Resource();
        r.name = f.name.isEmpty() ? f.slug : f.name;
        r.desc = (typeName(f.type) + (f.desc.isEmpty() ? "" : " · " + f.desc));
        r.icon = f.icon;
        r.slug = f.slug;
        r.projectType = f.type;
        r.website = f.website;
        Node icon = iconNode(r, 34);
        Ui.ListItem row = new Ui.ListItem(icon, r.name, r.desc, 48);
        StackPane detail = Ui.iconButton("info", 28, 14, "详情", () -> {
            ResourceInfo info = new ResourceInfo();
            info.platform = f.platform == null || f.platform.isEmpty()
                    ? (f.website != null && f.website.contains("curseforge") ? "curseforge" : "modrinth")
                    : f.platform;
            info.projectId = f.projectId == null || f.projectId.isEmpty() ? f.slug : f.projectId;
            info.slug = f.slug;
            info.name = f.name;
            info.desc = f.desc;
            info.icon = f.icon;
            info.website = f.website;
            info.projectType = f.type;
            info.resourceType = f.type;
            win.openResourceDetail(info);
        });
        detail.addEventHandler(MouseEvent.MOUSE_CLICKED, e -> e.consume());
        StackPane open = Ui.iconButton("external-link", 28, 14, "打开网页", () -> {
            if (f.website != null && !f.website.isEmpty()) openUrl(f.website);
            else win.toast("没有网页地址", f.name, 2);
        });
        open.addEventHandler(MouseEvent.MOUSE_CLICKED, e -> e.consume());
        StackPane remove = Ui.iconButton("trash-2", 28, 14, "取消收藏", () -> {
            data.favorites.remove(f);
            data.save();
            win.toast("已取消收藏", r.name, 1);
            win.refreshRight();
        });
        remove.addEventHandler(MouseEvent.MOUSE_CLICKED, e -> e.consume());
        row.addAction(detail);
        row.addAction(open);
        row.addAction(remove);
        return row;
    }

    private String typeName(String type) {
        return switch (type) {
            case "modpack" -> "整合包";
            case "datapack" -> "数据包";
            case "resourcepack" -> "资源包";
            case "shader" -> "光影包";
            case "world" -> "世界";
            default -> "Mod";
        };
    }

    private void openUrl(String url) {
        if (url == null || url.isEmpty()) {
            win.toast("没有网页地址", "该资源未提供链接", 2);
            return;
        }
        try {
            Shell.openUrl(url);
        } catch (Exception e) {
            win.toast("无法打开网页", url, 2);
        }
    }

    private static class Resource {
        String name, desc, icon;
        String zhName = "";
        String pid = "";
        String slug = "";
        String website = "";
        String projectType = "mod";
        String platform = "modrinth";
        java.util.List<String> loaders = new ArrayList<>();
        long cfId;
        int downloads;

        Resource() {
        }

    }

    private String projectTypeOf(String category) {
        return switch (category) {
            case "整合包" -> "modpack";
            case "数据包" -> "datapack";
            case "资源包" -> "resourcepack";
            case "光影包" -> "shader";
            case "世界" -> "world";
            default -> "mod";
        };
    }
}
