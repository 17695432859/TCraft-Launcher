package tcraft;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.stage.FileChooser;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

public class PageResourceDetail implements Page {

    private final MainWindow win;
    private final Data data = Data.get();
    private final ResourceInfo info;

    private List<ResourceVersion> allVersions;
    private String loadError = "";

    private String versionFilter;
    private boolean groupedDrop, groupedFold;

    private static final Map<String, String> CACHED_FOLDER = new ConcurrentHashMap<>();
    private final Map<String, String[]> depProjects = new ConcurrentHashMap<>();
    private final Map<String, CurseForge.Project> depProjectsCf = new ConcurrentHashMap<>();

    private VBox panResults;
    private FlowPane panFilter;
    private Ui.Card cardFilter;
    private StackPane panLoadHost;
    private HBox hintAlternative;
    private Label hintAlternativeText;
    private StackPane favButton;

    public PageResourceDetail(MainWindow win) {
        this.win = win;
        this.info = win.pendingResource != null ? win.pendingResource : new ResourceInfo();
    }

    @Override
    public double leftWidth() {
        return Lang.mode == 1 ? 190 : 160;
    }

    @Override
    public Node left() {
        VBox panel = new VBox(0);
        panel.setPadding(new Insets(18, 0, 0, 0));
        panel.setMaxWidth(Double.MAX_VALUE);
        panel.setMaxHeight(Double.MAX_VALUE);
        String[][] cats = {
                {"原版游戏", "box"}, {"Mod", "puzzle"}, {"整合包", "package"}, {"数据包", "file-box"},
                {"资源包", "image"}, {"光影包", "sun"}, {"世界", "earth"}, {"收藏夹", "heart"}};
        for (String[] c : cats) {
            Label group = c[0].equals("Mod") ? Ui.label("社区资源", 12, Theme.text) : null;
            if (group != null) {
                group.setOpacity(0.6);
                VBox.setMargin(group, new Insets(20, 5, 4, 13));
                panel.getChildren().add(group);
            }
            Ui.ListItem item = new Ui.ListItem(Theme.icon(c[1], 17, Theme.text), c[0], null, 36);
            item.setOnMouseClicked(e -> {
                data.downloadCategory = c[0];
                win.openPage("download", true);
            });
            VBox.setMargin(item, new Insets(0, 0, 1, 0));
            panel.getChildren().add(item);
        }
        return panel;
    }

    @Override
    public Node right() {
        ScrollPane scroll = Ui.scroll(new StackPane());
        VBox page = new VBox();
        page.setPadding(new Insets(22, 25, 30, 25));
        page.setFillWidth(true);
        page.setMinWidth(0);
        page.setMaxWidth(Double.MAX_VALUE);
        scroll.setContent(page);

        Ui.Card intro = Ui.card(null);
        intro.setContentPadding(new Insets(14, 20, 14, 20));
        intro.add(introResourceItem(), introButtons());
        VBox.setMargin(intro, new Insets(0, 0, 15, 0));
        page.getChildren().add(intro);

        hintAlternativeText = Ui.label("", 12.5, Color.web("#1c5aa8"));
        hintAlternativeText.setWrapText(true);
        hintAlternative = Ui.hint("", 0);
        hintAlternative.getChildren().setAll(Theme.icon("info", 16, Color.web("#1c5aa8")), hintAlternativeText);
        hintAlternative.setCursor(Cursor.HAND);
        hintAlternative.setOnMouseClicked(e -> hintAlternativeClick());
        hintAlternative.setManaged(false);
        hintAlternative.setVisible(false);
        VBox.setMargin(hintAlternative, new Insets(0, 0, 15, 0));
        page.getChildren().add(hintAlternative);

        cardFilter = Ui.card(null);
        cardFilter.setContentPadding(new Insets(8, 10, 8, 10));
        panFilter = new FlowPane(4, 4);
        panFilter.setAlignment(Pos.CENTER_LEFT);
        panFilter.setMaxWidth(Double.MAX_VALUE);
        cardFilter.add(panFilter);
        cardFilter.setManaged(false);
        cardFilter.setVisible(false);
        VBox.setMargin(cardFilter, new Insets(0, 0, 15, 0));
        page.getChildren().add(cardFilter);

        panResults = new VBox();
        panResults.setSpacing(15);
        panResults.setMinWidth(0);
        page.getChildren().add(panResults);

        panLoadHost = new StackPane();
        panLoadHost.getChildren().add(loadingCard());
        page.getChildren().add(panLoadHost);

        startLoad();
        return scroll;
    }

    private Node introResourceItem() {
        HBox row = new HBox(12);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getChildren().add(iconNode(info.icon, 42));

        VBox titleBox = new VBox(1);
        titleBox.setFillWidth(true);
        Label nameLabel = Ui.bold(
                info.name == null || info.name.isEmpty() ? "未命名资源" : info.name, 16, Theme.text);
        nameLabel.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
        nameLabel.setEllipsisString("…");
        nameLabel.setMinWidth(0);
        nameLabel.setMaxWidth(Double.MAX_VALUE);
        titleBox.getChildren().add(nameLabel);
        if (info.slug != null && !info.slug.isEmpty() && !info.slug.equals(info.name)) {
            Label slugLabel = Ui.label(info.slug, 11.5, Theme.gray2);
            slugLabel.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
            slugLabel.setEllipsisString("…");
            slugLabel.setMinWidth(0);
            slugLabel.setMaxWidth(Double.MAX_VALUE);
            titleBox.getChildren().add(slugLabel);
        }

        VBox texts = new VBox(3, titleBox);
        texts.setMinWidth(0);
        if (info.desc != null && !info.desc.isEmpty()) {
            Label desc = Ui.label(info.desc, 11.5, Theme.gray2);
            desc.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
            desc.setWrapText(false);
            desc.setMinWidth(0);
            desc.setMaxWidth(420);
            texts.getChildren().add(desc);
        }
        texts.getChildren().add(Ui.label(metaLine(), 11.5, Theme.gray2));
        HBox.setHgrow(texts, Priority.ALWAYS);
        row.getChildren().add(texts);

        Label platform = Ui.label(info.isCurseForge() ? "CurseForge" : "Modrinth", 11.5, Theme.gray2);
        platform.setAlignment(Pos.TOP_RIGHT);
        HBox.setMargin(platform, new Insets(2, 0, 0, 10));
        row.getChildren().add(platform);
        VBox.setMargin(row, new Insets(0, 0, 12, 0));
        return row;
    }

    private String metaLine() {
        StringBuilder sb = new StringBuilder();
        List<String> ls = info.loaders();
        if (ls != null && !ls.isEmpty()) {
            List<String> names = new ArrayList<>();
            for (String l : ls) {
                String c = cap(l);
                if (c != null && !c.isEmpty()) names.add(c);
            }
            if (!names.isEmpty()) sb.append(String.join(" / ", names)).append("  ·  ");
        }
        sb.append(Lang.tf("%s 次下载", downloadText(info.downloads)));
        return sb.toString();
    }

    private static String downloadText(long n) {
        if (Lang.mode == 1) {
            if (n >= 1_000_000_000L) return String.format(java.util.Locale.ROOT, "%.2fB", n / 1_000_000_000d);
            if (n >= 1_000_000L) return String.format(java.util.Locale.ROOT, "%.2fM", n / 1_000_000d);
            if (n >= 1_000L) return String.format(java.util.Locale.ROOT, "%.1fK", n / 1_000d);
            return String.valueOf(n);
        }
        boolean tw = Lang.mode == 2;
        if (n >= 100_000_000L) {
            return String.format(java.util.Locale.ROOT, "%.2f %s", n / 100_000_000d, tw ? "億" : "亿");
        }
        if (n >= 10_000L) return Math.round(n / 10_000d) + (tw ? " 萬" : " 万");
        return String.valueOf(n);
    }

    private Node introButtons() {
        FlowPane row = new FlowPane(12, 8);
        row.setAlignment(Pos.CENTER_LEFT);
        StackPane web = Ui.button(Lang.t("转到 ") + (info.isCurseForge() ? "CurseForge" : "Modrinth"),
                Ui.BTN_THEME, () -> openUrl(websiteOf()));
        StackPane copy = Ui.button("复制名称", Ui.BTN_NORMAL, this::copyName);
        favButton = Ui.button(favoriteNow() ? "取消收藏" : "收藏", Ui.BTN_NORMAL, this::toggleFavorite);
        row.getChildren().addAll(web, copy, favButton);
        return row;
    }

    private void startLoad() {
        allVersions = null;
        loadError = "";
        panLoadHost.getChildren().setAll(loadingCard());
        panLoadHost.setVisible(true);
        panLoadHost.setManaged(true);
        panResults.getChildren().clear();
        String pid = info.projectId.isEmpty() ? info.slug : info.projectId;
        Threads.start("TCL-ResourceDetail-Files", () -> {
            try {
                List<ResourceVersion> list = new ArrayList<>();
                if (info.isCurseForge()) {
                    // 旧收藏可能只有 slug
                    if (!pid.matches("\\d+")) {
                        throw new Exception(Lang.t("该收藏缺少 CurseForge 的数字 id，请取消收藏后重新收藏"));
                    }
                    for (Object o : CurseForge.projectFiles(Long.parseLong(pid))) {
                        ResourceVersion v = ResourceVersion.fromCurseForgeJson(Json.obj(o), expectedType());
                        if (!v.downloadUrls.isEmpty()) list.add(v);
                    }
                } else {
                    for (Object o : Modrinth.projectVersions(pid)) {
                        ResourceVersion v = ResourceVersion.fromModrinthJson(Json.obj(o), expectedType());
                        if (!v.downloadUrls.isEmpty()) list.add(v);
                    }
                }
                resolveDependencies(list);
                Platform.runLater(() -> {
                    allVersions = list;
                    loadFinished();
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    loadError = e.getMessage() == null ? "网络错误" : e.getMessage();
                    showLoadError();
                });
            }
        });
    }

    private Ui.Card loadingCard() {
        Ui.Card card = Ui.card(null);
        card.setContentPadding(new Insets(18, 22, 16, 22));
        card.setMaxWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        card.add(new Ui.Loading(220, 90, "正在获取版本列表"));
        return card;
    }

    private void showLoadError() {
        VBox err = new VBox(12);
        err.setAlignment(Pos.CENTER);
        err.setPadding(new Insets(30, 20, 30, 20));
        err.setMaxWidth(470);
        err.getChildren().add(Theme.icon("triangle-alert", 34, Color.web("#9a6512")));
        Label msg = Ui.label(Lang.t("获取版本列表失败：") + loadError, 13, Theme.text);
        msg.setWrapText(true);
        msg.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        String suffix = info.isCurseForge()
                ? "该资源来自 CurseForge：请检查网络后重试；未配置官方 Key 时会自动使用镜像。"
                : "请检查网络后重试；也可点上方「转到 Modrinth」手动查看。";
        Label tip = Ui.label(suffix, 12, Theme.gray2);
        tip.setWrapText(true);
        tip.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        HBox actions = new HBox(10);
        actions.setAlignment(Pos.CENTER);
        actions.getChildren().add(Ui.button("重试", Ui.BTN_THEME, this::startLoad));
        err.getChildren().addAll(msg, tip, actions);
        err.setBackground(Ui.fill(Theme.cardBg, 14));
        panLoadHost.getChildren().setAll(err);
        panLoadHost.setVisible(true);
        panLoadHost.setManaged(true);
    }

    private String expectedType() {
        String t = info.resourceType == null || info.resourceType.isEmpty() ? info.projectType : info.resourceType;
        return t.isEmpty() ? "mod" : t;
    }

    private void resolveDependencies(List<ResourceVersion> list) {
        List<String> ids = new ArrayList<>();
        for (ResourceVersion v : list) {
            for (String d : v.rawDependencies) {
                if (!ids.contains(d)) ids.add(d);
            }
        }
        if (ids.isEmpty()) return;
        if (info.isCurseForge()) {
            // 8 并发逐查
            java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(ids.size());
            java.util.concurrent.Semaphore gate = new java.util.concurrent.Semaphore(8);
            for (String id : ids) {
                Http.pool().execute(() -> {
                    try {
                        gate.acquire();
                        try {
                            depProjectsCf.put(id, CurseForge.projectInfo(Long.parseLong(id)));
                        } finally {
                            gate.release();
                        }
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                    } catch (Exception e) {
                        data.log("未找到 ID " + id + " 的前置信息：" + Log.describe(e));
                    } finally {
                        latch.countDown();
                    }
                });
            }
            try {
                if (!latch.await(25, java.util.concurrent.TimeUnit.SECONDS)) {
                    data.log("前置项目信息获取超时，未完成的前置按无法解析处理");
                }
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            }
            // 拉完再串行填
            for (String id : ids) {
                if (depProjectsCf.containsKey(id)) fillDependencies(list, id);
            }
        } else {
            try {
                for (Object o : Modrinth.projectsInfo(ids)) {
                    Map<String, Object> m = Json.obj(o);
                    String id = Json.str(m, "project_id", "");
                    if (id.isEmpty()) continue;
                    depProjects.put(id, new String[]{
                            Json.str(m, "title", Json.str(m, "slug", id)),
                            Json.str(m, "slug", ""),
                            Json.str(m, "description", ""),
                            Json.str(m, "icon_url", ""),
                            firstType(m, info.projectType)});
                    fillDependencies(list, id);
                }
            } catch (Exception e) {
                data.log("前置项目信息获取失败：" + Log.describe(e));
            }
            for (String id : ids) {
                if (!depProjects.containsKey(id)) data.log("未找到 ID " + id + " 的前置信息");
            }
        }
    }

    private void fillDependencies(List<ResourceVersion> list, String depId) {
        for (ResourceVersion v : list) {
            if (v.rawDependencies.contains(depId) && !v.dependencies.contains(depId)) {
                v.dependencies.add(depId);
            }
        }
    }

    private String firstType(Map<String, Object> hit, String fallback) {
        for (Object c : Json.arr(hit.get("project_type"))) {
            String t = String.valueOf(c);
            if (!t.isEmpty()) return t;
        }
        return fallback;
    }

    private List<ResourceVersion> getResults() {
        List<ResourceVersion> results = allVersions;
        String target = expectedType();
        List<ResourceVersion> out = new ArrayList<>();
        if (target.equals("shader") || target.equals("resourcepack")) {
            return new ArrayList<>(results);
        }
        for (ResourceVersion r : results) {
            if (r.resourceType.equals(target)) out.add(r);
        }
        return out;
    }

    private void loadFinished() {
        List<ResourceVersion> results = getResults();
        panLoadHost.setVisible(false);
        panLoadHost.setManaged(false);

        boolean[] dropFlags = {false, false, true, true};
        boolean[] foldFlags = {false, true, false, true};
        int chosen = dropFlags.length - 1;
        for (int i = 0; i < dropFlags.length; i++) {
            if (buildFilters(results, dropFlags[i], foldFlags[i]).size() < 9) {
                chosen = i;
                break;
            }
        }
        groupedDrop = dropFlags[chosen];
        groupedFold = foldFlags[chosen];
        List<String> filters = buildFilters(results, groupedDrop, groupedFold);

        if (filters.size() < 2) {
            cardFilter.setVisible(false);
            cardFilter.setManaged(false);
            versionFilter = null;
        } else {
            cardFilter.setVisible(true);
            cardFilter.setManaged(true);
            filters.add(0, "全部");
            panFilter.getChildren().clear();
            final List<String> chosenFilters = filters;
            String autoGroup = null;
            if (!info.targetVersion.isEmpty()) {
                boolean has = false;
                for (ResourceVersion v : results) {
                    if (v.gameVersions.contains(info.targetVersion)) {
                        has = true;
                        break;
                    }
                }
                if (has) autoGroup = ResourceVersion.groupedName(info.targetVersion, groupedDrop, groupedFold);
            }
            String toCheck = autoGroup != null ? autoGroup : "全部";
            versionFilter = toCheck.equals("全部") ? null : toCheck;
            for (String f : chosenFilters) {
                panFilter.getChildren().add(filterButton(f, f.equals(toCheck)));
            }
        }
        updateFilterResult();
    }

    private List<String> buildFilters(List<ResourceVersion> results, boolean byDrop, boolean foldOld) {
        List<String> out = new ArrayList<>();
        for (ResourceVersion v : results) {
            for (String gv : v.gameVersions) {
                String g = ResourceVersion.groupedName(gv, byDrop, foldOld);
                if (!out.contains(g)) out.add(g);
            }
        }
        out.sort((a, b) -> ResourceVersion.compareVersion(b, a));
        return out;
    }

    private Node filterButton(String text, boolean checked) {
        StackPane btn = new StackPane();
        Label lab = Ui.label(text, 12, checked ? Color.WHITE : Theme.text);
        btn.getChildren().add(lab);
        btn.setPadding(new Insets(5, 12, 5, 12));
        btn.setCursor(Cursor.HAND);
        applyFilterBg(btn, checked);
        btn.setOnMouseClicked(e -> {
            versionFilter = text.equals("全部") ? null : text;
            for (Node n : panFilter.getChildren()) {
                applyFilterBg(n, n == btn);
                if (n instanceof StackPane sp && sp.getChildren().get(0) instanceof Label l) {
                    l.setTextFill(n == btn ? Color.WHITE : Theme.text);
                }
            }
            updateFilterResult();
        });
        return btn;
    }

    private void applyFilterBg(Node n, boolean checked) {
        if (n instanceof Region r) {
            r.setBackground(Ui.fill(checked ? Theme.accent : Theme.cardBg, 7));
        }
    }

    private void updateFilterResult() {
        List<ResourceVersion> results = getResults();
        String targetCardName = "";
        if (!info.targetVersion.isEmpty() || !info.targetLoader.isEmpty()) {
            targetCardName = (info.targetLoader.isEmpty() ? "" : cap(info.targetLoader) + " ")
                    + info.targetVersion + "（所选版本）";
        }
        Map<String, List<ResourceVersion>> dict = new TreeMap<>(cardSorter(targetCardName));
        dict.put("其他", new ArrayList<>());
        for (ResourceVersion v : results) {
            for (String gv : v.gameVersions) {
                if (versionFilter != null
                        && !ResourceVersion.groupedName(gv, groupedDrop, groupedFold).equals(versionFilter)) {
                    continue;
                }
                String verName = ResourceVersion.groupedName(gv, false, false);
                List<String> loaders = new ArrayList<>();
                if (info.loaders().size() > 1 && v.resourceType.equals("mod") && ResourceVersion.isStandard(verName)) {
                    for (String l : v.loaders) {
                        if (info.loaders().contains(l.toLowerCase(java.util.Locale.ROOT))) loaders.add(cap(l) + " ");
                    }
                }
                if (loaders.isEmpty()) loaders.add("");
                for (String loader : loaders) {
                    String key = loader + verName;
                    List<ResourceVersion> bucket = dict.computeIfAbsent(key, k -> new ArrayList<>());
                    if (!bucket.contains(v)) bucket.add(v);
                }
            }
        }
        if (!targetCardName.isEmpty()
                && (versionFilter == null
                || ResourceVersion.groupedName(info.targetVersion, groupedDrop, groupedFold).startsWith(versionFilter))) {
            List<ResourceVersion> targetList = dict.computeIfAbsent(targetCardName, k -> new ArrayList<>());
            for (ResourceVersion v : results) {
                if (!v.gameVersions.contains(info.targetVersion)) continue;
                if (!info.targetLoader.isEmpty()
                        && !v.loaders.contains(info.targetLoader)
                        && !v.loaders.isEmpty()) continue;
                if (!targetList.contains(v)) targetList.add(v);
            }
        }
        panResults.getChildren().clear();
        List<Ui.Card> cards = new ArrayList<>();
        for (Map.Entry<String, List<ResourceVersion>> pair : dict.entrySet()) {
            if (pair.getValue().isEmpty()) continue;
            if (pair.getKey().equals(targetCardName.replace("（所选版本）", ""))) continue;
            Ui.Card card = Ui.card(pair.getKey());
            card.setCollapsible(true);
            card.setContentPadding(new Insets(4, 18, 10, 18));
            VBox stack = new VBox();
            stack.setSpacing(2);
            if (pair.getKey().equals(targetCardName)) {
                buildCardContent(stack, pair.getValue());
            } else {
                card.setLazyContent(() -> buildCardContent(stack, pair.getValue()));
            }
            card.add(stack);
            if (pair.getKey().equals(targetCardName)) card.setCollapsed(false);
            else card.setCollapsed(true);
            cards.add(card);
            if (pair.getKey().equals("其他")) {
                ((VBox) card.content.getChildren().get(0)).getChildren().add(0,
                        Ui.hint("由于版本信息更新缓慢，可能无法识别刚更新的 MC 版本。几天后即可正常识别。", 1));
            }
        }
        if (cards.size() == 1) cards.get(0).setCollapsed(false);
        panResults.getChildren().addAll(cards);
        if (cards.isEmpty()) {
            panResults.getChildren().add(Ui.hint("没有适用于当前筛选的版本。", 0));
        }
        updateHintAlternative();
    }

    private Comparator<String> cardSorter(String topmost) {
        return (x, y) -> {
            if (x.equals(y)) return 0;
            if (x.equals(topmost)) return -1;
            if (y.equals(topmost)) return 1;
            boolean sx = !x.contains(".");
            boolean sy = !y.contains(".");
            if (sx && sy) return x.compareTo(y);
            if (sx) return 1;
            if (sy) return -1;
            int c = ResourceVersion.compareVersion(stripFirstWord(y), stripFirstWord(x));
            if (c != 0) return c;
            return y.compareTo(x);
        };
    }

    private static String stripFirstWord(String s) {
        int i = s.indexOf(' ');
        return i >= 0 ? s.substring(i + 1) : s;
    }

    private void buildCardContent(VBox stack, List<ResourceVersion> versions) {
        List<ResourceVersion> sorted = new ArrayList<>(versions);
        sorted.sort((a, b) -> b.releaseDate.compareToIgnoreCase(a.releaseDate));
        boolean hasDuplicates = distinctCount(sorted, v -> v.display) != sorted.size();
        List<String> deps = new ArrayList<>();
        if (!expectedType().equals("modpack")) {
            for (ResourceVersion v : sorted) {
                for (String d : v.dependencies) {
                    if (!deps.contains(d)) deps.add(d);
                }
            }
        }
        if (!deps.isEmpty()) {
            stack.getChildren().add(sectionLabel("前置资源", new Insets(6, 2, 5, 6)));
            for (String d : deps) {
                Node item = depRow(d);
                if (item != null) stack.getChildren().add(item);
            }
            stack.getChildren().add(sectionLabel("版本列表", new Insets(12, 2, 5, 6)));
        }
        for (ResourceVersion v : sorted) {
            stack.getChildren().add(versionRow(v, hasDuplicates));
        }
        Region tail = new Region();
        tail.setPrefHeight(10);
        stack.getChildren().add(tail);
    }

    private Label sectionLabel(String text, Insets margin) {
        Label lab = Ui.label(text, 14, Theme.text);
        VBox.setMargin(lab, margin);
        return lab;
    }

    private Node versionRow(ResourceVersion v, boolean isBadDisplay) {
        Node icon = releaseIcon(v.releaseType);
        Ui.ListItem row = new Ui.ListItem(icon, v.title(isBadDisplay), v.infoLine(), 42);
        if (expectedType().equals("modpack")) {
            row.setOnMouseClicked(e -> installModpack(v));
            StackPane save = Ui.iconButton("save", 28, 15, "另存为", () -> save(v));
            save.addEventHandler(MouseEvent.MOUSE_CLICKED, MouseEvent::consume);
            row.addAction(save);
        } else {
            row.setOnMouseClicked(e -> save(v));
        }
        return row;
    }

    private Node depRow(String depId) {
        String name, slug = "", desc = "", icon = "", type = info.projectType;
        if (info.isCurseForge()) {
            CurseForge.Project p = depProjectsCf.get(depId);
            if (p == null) return null;
            name = p.name;
            slug = p.slug;
            desc = p.summary;
            icon = p.icon;
        } else {
            String[] d = depProjects.get(depId);
            if (d == null) return null;
            name = d[0];
            slug = d[1];
            desc = d[2];
            icon = d[3];
            type = d[4].isEmpty() ? "mod" : d[4];
        }
        String fSlug = slug, fName = name, fType = type, fIcon = icon, fDesc = desc;
        Ui.ListItem row = new Ui.ListItem(iconNode(fIcon, 30), fName, fDesc, 44);
        row.setOnMouseClicked(e -> {
            ResourceInfo dep = info.isCurseForge()
                    ? ResourceInfo.curseforge(Long.parseLong(depId), fSlug, fName, fType)
                    : ResourceInfo.modrinth(depId, fSlug, fName, fType);
            dep.targetVersion = info.targetVersion;
            dep.targetLoader = info.targetLoader;
            win.pendingResource = dep;
            win.reloadPage();
        });
        return row;
    }

    private Node releaseIcon(int type) {
        return switch (type) {
            case 0 -> Theme.icon("circle-check", 17, Color.web("#1f7a45"));
            case 1 -> Theme.icon("flask-conical", 17, Color.web("#9a6512"));
            default -> Theme.icon("flask-conical", 17, Color.web("#a52a2a"));
        };
    }

    private void updateHintAlternative() {
        String target = expectedType();
        String other = target.equals("mod") ? "datapack" : target.equals("datapack") ? "mod" : "";
        boolean show = false;
        if (!other.isEmpty() && allVersions != null) {
            for (ResourceVersion v : allVersions) {
                if (v.resourceType.equals(other)) {
                    show = true;
                    break;
                }
            }
        }
        hintAlternative.setVisible(show);
        hintAlternative.setManaged(show);
        if (show) {
            hintAlternativeText.setText(target.equals("mod")
                    ? "以下是该项目的 Mod 版本。点击这里查看其数据包版本。"
                    : "以下是该项目的数据包版本。点击这里查看其 Mod 版本。");
        }
    }

    private void hintAlternativeClick() {
        String target = expectedType();
        info.resourceType = target.equals("mod") ? "datapack" : "mod";
        win.reloadPage();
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

    private String subFolder(String type) {
        return switch (type) {
            case "modpack" -> "modpacks";
            case "datapack" -> "";
            case "resourcepack" -> "resourcepacks";
            case "shader" -> "shaderpacks";
            case "world" -> "saves";
            default -> "mods";
        };
    }

    private String instanceLoaderKey(Data.Instance ins) {
        if (ins == null || ins.loader == null || ins.loader.isEmpty() || ins.loader.equals("原版")) return "";
        return ins.loader.toLowerCase(java.util.Locale.ROOT);
    }

    private boolean versionCompatible(List<String> gameVersions, String vanilla) {
        if (gameVersions.isEmpty() || gameVersions.contains("未知版本")) return true;
        if (vanilla == null || vanilla.isEmpty()) return true;
        if (gameVersions.contains(vanilla)) return true;
        int drop = ResourceVersion.versionDrop(vanilla);
        if (drop == 209) return false;
        for (String v : gameVersions) {
            if (ResourceVersion.versionDrop(v) == drop) return true;
        }
        return false;
    }

    private String folderOf(Data.Instance ins) {
        return Isolation.run(ins).toString();
    }

    private static long lastModified(String dir, String sub) {
        File f = new File(dir, sub);
        File[] arr = f.listFiles();
        long t = f.lastModified();
        if (arr != null) {
            for (File c : arr) t = Math.max(t, c.lastModified());
        }
        return t;
    }

    private boolean instanceSuitable(Data.Instance ins, ResourceVersion file, List<String> allowed) {
        if ((file.resourceType.equals("mod") || file.resourceType.equals("datapack"))
                && !versionCompatible(file.gameVersions, ins.version)) {
            return false;
        }
        if (allowed.isEmpty()) return true;
        String il = instanceLoaderKey(ins);
        if (il.isEmpty()) return false;
        for (String l : allowed) {
            if (l.equalsIgnoreCase(il)) return true;
        }
        return false;
    }

    private String findDefaultFolder(ResourceVersion file) {
        String type = file.resourceType;
        String sub = subFolder(type);
        String cached = CACHED_FOLDER.get(type);
        if (cached != null) return cached;
        List<String> allowed = !file.loaders.isEmpty() ? file.loaders : info.loaders();
        Data.Instance current = data.instance();
        if (current != null && instanceSuitable(current, file, allowed)) {
            return Paths.get(folderOf(current), sub).toString();
        }
        List<Data.Instance> suitable = new ArrayList<>();
        for (Data.Instance ins : data.instances) {
            if (instanceSuitable(ins, file, allowed)) suitable.add(ins);
        }
        if (!suitable.isEmpty()) {
            suitable.sort((a, b) -> Long.compare(lastModified(folderOf(b), sub), lastModified(folderOf(a), sub)));
            return Paths.get(folderOf(suitable.get(0)), sub).toString();
        }
        // 世界存档不依赖游戏版本和加载器；没有实例时也应落到当前游戏目录的 saves
        if (type.equals("world")) {
            return Paths.get(data.gameDir, "saves").toString();
        }
        Platform.runLater(() -> win.toast("没有合适的版本", "当前 MC 文件夹中没有找到适配的游戏版本，已定位到根目录。", 2));
        return data.gameDir;
    }

    private String preferredFileName(ResourceVersion file, String original) {
        int mode = Data.get().getInt("ToolDownloadTranslateV2", 0);
        if (mode <= 0) return original;
        String ext = "." + extOf(file);
        String originalBase = original.endsWith(ext)
                ? original.substring(0, original.length() - ext.length()) : original;
        String title = (file.display == null || file.display.isBlank() ? originalBase : file.display)
                .replaceAll("[\\\\/:*?\"<>|~]", "-").trim();
        String version = file.version == null ? "" : file.version.replaceAll("[\\\\/:*?\"<>|~]", "-").trim();
        return switch (mode) {
            case 1 -> title + (version.isEmpty() ? "" : "-" + version) + ext;
            case 2 -> title + ext;
            case 3 -> originalBase + (version.isEmpty() ? "" : "-" + version) + ext;
            case 4 -> title + "-" + originalBase + ext;
            default -> original;
        };
    }

    private void save(ResourceVersion file) {
        String type = file.resourceType;
        String desc = typeName(type);
        if (type.equals("modpack")) {
            Platform.runLater(() -> {
                FileChooser chooser = new FileChooser();
                chooser.setTitle(Lang.t("选择保存位置"));
                chooser.setInitialFileName(file.fileName);
                chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(Lang.t(desc + "文件"), "*." + extOf(file)));
                File target = chooser.showSaveDialog(win.stage);
                if (target == null) return;
                startDownloadTask(desc, file, target.toPath(), new ArrayList<>());
            });
            return;
        }
        win.toast("正在查找适合的游戏版本……", info.name, 0);
        Threads.start("TCL-ResourceDetail-Save", () -> {
            try {
                String defaultFolder = findDefaultFolder(file);
                List<DepDownload> depFiles = new ArrayList<>();
                List<String> unresolvedNames = new ArrayList<>();
                if (type.equals("mod") && !file.rawDependencies.isEmpty()) {
                    try {
                        collectMissingDependencies(file, defaultFolder, new java.util.HashSet<>(),
                                depFiles, unresolvedNames, 0);
                        if (!depFiles.isEmpty() || !unresolvedNames.isEmpty()) {
                            data.log("必需前置检查完成：" + depFiles.size() + " 个可自动下载，"
                                    + unresolvedNames.size() + " 个无法解析");
                        }
                    } catch (Exception e) {
                        data.log("检查 Mod 必需前置失败，跳过检查：" + Log.describe(e));
                    }
                }
                // Mod 文件名里的 ~ 会导致 Mixin 加载失败
                String rawName = type.equals("mod") ? file.fileName.replace("~", "-") : file.fileName;
                final String fileName = preferredFileName(file, rawName);
                final String folder = defaultFolder;
                final List<DepDownload> deps = depFiles;
                final List<String> unresolved = unresolvedNames;
                Platform.runLater(() -> {
                    FileChooser chooser = new FileChooser();
                    chooser.setTitle(Lang.t("选择保存位置"));
                    File init = new File(folder);
                    if (!init.isDirectory()) init.mkdirs();
                    if (init.isDirectory()) chooser.setInitialDirectory(init);
                    chooser.setInitialFileName(fileName);
                    chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(Lang.t(desc + "文件"), "*." + extOf(file)));
                    File target = chooser.showSaveDialog(win.stage);
                    if (target == null) return;
                    if (!deps.isEmpty()) {
                        askDownloadDeps(deps, unresolved, file, target.toPath());
                    } else {
                        if (!unresolved.isEmpty()) {
                            win.toast("前置无法自动解析", Lang.t("请手动下载：") + String.join(Lang.t("、"), unresolved), 3);
                        }
                        startDownloadTask(desc, file, target.toPath(), new ArrayList<>());
                    }
                });
            } catch (Exception e) {
                data.log("保存资源文件失败：" + Log.describe(e));
                Platform.runLater(() -> win.toast("保存失败", e.getMessage() == null ? "未知错误" : e.getMessage(), 3));
            }
        });
    }

    private void askDownloadDeps(List<DepDownload> deps, List<String> unresolved, ResourceVersion file, Path target) {
        StringBuilder msg = new StringBuilder(Lang.t("该资源需要以下前置，但在目标文件夹中未发现它们：\n"));
        for (int i = 0; i < deps.size(); i++) {
            msg.append(deps.get(i).name);
            if (i < deps.size() - 1) msg.append("、");
        }
        if (!unresolved.isEmpty()) {
            msg.append(Lang.tf("；另有以下前置无法自动解析，需要手动下载：%s", String.join(Lang.t("、"), unresolved)));
        }
        msg.append(Lang.t("\n是否一并下载这些前置？"));
        VBox card = new VBox(12);
        card.setPadding(new Insets(18, 20, 16, 20));
        card.setPrefWidth(430);
        card.setBackground(Ui.fill(Theme.dialogBg, 12));
        card.setEffect(Theme.shadow(22, 4, 0.32, Theme.text));
        Label title = Ui.bold("发现缺失的前置", 17, Theme.text);
        Label body = Ui.label(msg.toString(), 12.5, Theme.gray1);
        body.setWrapText(true);
        HBox buttons = new HBox(10);
        buttons.setAlignment(Pos.CENTER_RIGHT);
        StackPane cancel = Ui.button("取消", Ui.BTN_NORMAL, win::closeModal);
        StackPane skip = Ui.button("仅下载原资源", Ui.BTN_NORMAL, () -> {
            win.closeModal();
            startDownloadTask(typeName(file.resourceType), file, target, new ArrayList<>());
        });
        StackPane ok = Ui.button("一并下载", Ui.BTN_THEME, () -> {
            win.closeModal();
            startDownloadTask(typeName(file.resourceType), file, target, deps);
        });
        buttons.getChildren().addAll(cancel, skip, ok);
        card.getChildren().addAll(title, body, buttons);
        win.showModal(card);
    }

    private static class DepDownload {
        final String name;
        final ResourceVersion version;

        DepDownload(String name, ResourceVersion version) {
            this.name = name;
            this.version = version;
        }
    }

    private void startDownloadTask(String desc, ResourceVersion file, Path target, List<DepDownload> deps) {
        if (target.getParent() != null) {
            CACHED_FOLDER.put(file.resourceType, target.getParent().toString());
        }
        boolean openAfterDone = !file.resourceType.equals("modpack");
        Tasks.Task task = new Tasks.Task(desc + "下载：" + ResourceVersion.stripExtension(target.getFileName().toString()));
        task.subs.add(new Tasks.SubTask("下载文件"));
        boolean hasDeps = !deps.isEmpty();
        if (hasDeps) task.subs.add(new Tasks.SubTask("下载前置文件"));
        String ext = extOf(file).toLowerCase(java.util.Locale.ROOT);
        boolean worldZip = file.resourceType.equals("world") && ext.equals("zip");
        // 子任务用引用
        Tasks.SubTask worldSub = worldZip ? new Tasks.SubTask("安装世界存档") : null;
        if (worldSub != null) task.subs.add(worldSub);
        Path[] installedWorld = new Path[1];
        Tasks.INSTANCE.add(task);
        win.openPage("tasks", true);
        Threads.start("TCL-ResourceSave-" + file.fileName, () -> {
            try {
                task.subs.get(0).state = Tasks.State.RUNNING;
                task.stage = "下载 " + file.fileName;
                tryDownload(task, file.downloadUrls, target, file.hash);
                task.subs.get(0).state = Tasks.State.DONE;
                if (hasDeps) {
                    task.subs.get(1).state = Tasks.State.RUNNING;
                    task.stage = "下载前置文件";
                    Path dir = target.getParent();
                    Path dirAbs = dir.toAbsolutePath().normalize();
                    int i = 0;
                    for (DepDownload d : deps) {
                        if (task.canceled) throw new java.io.IOException(Lang.t("已取消"));
                        // fileName 可能带 ../ 归一化后须在目标目录内
                        Path depTarget = dir.resolve(d.version.fileName.replace("~", "-")).toAbsolutePath().normalize();
                        if (!depTarget.startsWith(dirAbs)) {
                            data.log("前置文件名包含非法路径，已跳过：" + d.version.fileName);
                            continue;
                        }
                        // never overwrite an existing dependency without user confirmation
                        if (Files.exists(depTarget)) {
                            i++;
                            task.subs.get(1).progress = i / (double) deps.size();
                            continue;
                        }
                        tryDownload(task, d.version.downloadUrls, depTarget, d.version.hash);
                        i++;
                        task.subs.get(1).progress = i / (double) deps.size();
                    }
                    task.subs.get(1).state = Tasks.State.DONE;
                }
                if (worldZip && worldSub != null) {
                    worldSub.state = Tasks.State.RUNNING;
                    task.stage = "解压世界存档";
                    installedWorld[0] = installWorldArchive(target, target.getParent());
                    try {
                        Files.deleteIfExists(target);
                    } catch (java.io.IOException ignored) {
                    }
                    worldSub.state = Tasks.State.DONE;
                }
                task.state = Tasks.State.DONE;
                task.progress = 1;
                task.stage = "下载完成";
                data.log("已下载资源：" + file.fileName + " → " + target);
                final Path installed = installedWorld[0];
                Platform.runLater(() -> {
                    if (installed != null) {
                        win.toast("世界已安装", installed.getFileName().toString(), 1);
                    } else {
                        win.toast("下载完成", file.fileName, 1);
                    }
                    if (openAfterDone) openFolderQuiet(installed != null ? installed : target.getParent());
                });
            } catch (Exception e) {
                task.subs.forEach(sub -> {
                    if (sub.state == Tasks.State.RUNNING) sub.state = Tasks.State.FAILED;
                });
                if (task.canceled) {
                    task.state = Tasks.State.CANCELED;
                    task.stage = "已取消";
                } else {
                    task.state = Tasks.State.FAILED;
                    task.stage = e.getMessage() == null ? "下载失败" : e.getMessage();
                    task.error = task.stage;
                    Platform.runLater(() -> win.toast("下载失败", task.stage, 3));
                }
            } finally {
            }
        });
    }

    private void tryDownload(Tasks.Task task, List<String> urls, Path target, String sha1) throws Exception {
        Exception last = null;
        for (String url : urls) {
            try {
                Modrinth.downloadUrl(task, url, target, sha1);
                return;
            } catch (Exception e) {
                if (task.canceled) throw e;
                last = e;
            }
        }
        if (last != null) throw last;
        throw new java.io.IOException("没有可用的下载地址");
    }

    private static void unzipTo(Path zip, Path targetDir) throws java.io.IOException {
        final long maxBytes = 4L * 1024 * 1024 * 1024;
        final long maxEntry = 2L * 1024 * 1024 * 1024;
        final int maxEntries = 200000;
        Path base = targetDir.toAbsolutePath().normalize();
        long total = 0;
        int count = 0;
        try (java.util.zip.ZipFile zf = new java.util.zip.ZipFile(zip.toFile())) {
            var entries = zf.entries();
            while (entries.hasMoreElements()) {
                java.util.zip.ZipEntry entry = entries.nextElement();
                if (++count > maxEntries) throw new java.io.IOException("压缩包条目过多");
                String entryName = entry.getName().replace('\\', '/');
                Path out = base.resolve(entryName).normalize();
                if (!out.startsWith(base)) continue; // 防路径穿越
                if (entry.isDirectory() || entryName.endsWith("/")) {
                    Files.createDirectories(out);
                } else {
                    if (entry.getSize() > maxEntry) throw new java.io.IOException("压缩包单条目过大");
                    Files.createDirectories(out.getParent());
                    try (var in = zf.getInputStream(entry); var outStream = Files.newOutputStream(out)) {
                        total += Io.copy(in, outStream, maxBytes - total);
                    }
                }
            }
        }
    }

    private static Path installWorldArchive(Path zip, Path parent) throws java.io.IOException {
        if (parent == null) throw new java.io.IOException("没有可用的世界保存目录");
        Path base = parent.toAbsolutePath().normalize();
        Files.createDirectories(base);
        Path temp = Files.createTempDirectory(base, ".tcl-world-");
        Path target = null;
        try {
            unzipTo(zip, temp);
            Path root = findWorldRoot(temp);
            if (root == null) throw new java.io.IOException("压缩包内没有找到有效的世界存档");
            target = uniqueWorldDir(base, worldFolderName(zip));
            copyWorldTree(root, target);
            if (!hasWorldLevel(target)) {
                throw new java.io.IOException("世界存档缺少 level.dat");
            }
            return target;
        } catch (java.io.IOException | RuntimeException e) {
            deleteTree(target);
            throw e;
        } finally {
            deleteTree(temp);
        }
    }

    private static Path findWorldRoot(Path extracted) throws java.io.IOException {
        if (hasWorldLevel(extracted)) return extracted;
        List<Path> candidates = new ArrayList<>();
        try (var walk = Files.walk(extracted, 12)) {
            walk.filter(Files::isDirectory)
                    .forEach(dir -> {
                        if (hasWorldLevel(dir)) candidates.add(dir);
                    });
        }
        if (candidates.isEmpty()) return null;
        candidates.sort(Comparator.comparingInt(Path::getNameCount));
        int depth = candidates.get(0).getNameCount();
        long sameDepth = candidates.stream().filter(p -> p.getNameCount() == depth).count();
        if (sameDepth > 1) throw new java.io.IOException("压缩包内找到多个世界存档，无法确定安装哪一个");
        return candidates.get(0);
    }

    private static boolean hasWorldLevel(Path dir) {
        return Files.isRegularFile(dir.resolve("level.dat"))
                || Files.isRegularFile(dir.resolve("special_level.dat"));
    }

    private static String worldFolderName(Path zip) {
        String name = zip.getFileName() == null ? "" : zip.getFileName().toString();
        int dot = name.lastIndexOf('.');
        if (dot > 0) name = name.substring(0, dot);
        name = name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", " ").trim();
        name = name.replaceAll("[. ]+$", "");
        if (name.isEmpty()) name = "World";
        if (name.length() > 80) name = name.substring(0, 80).trim();
        return name;
    }

    private static Path uniqueWorldDir(Path base, String name) {
        Path target = base.resolve(name);
        int index = 2;
        while (Files.exists(target)) {
            target = base.resolve(name + " (" + index + ")");
            index++;
        }
        return target;
    }

    private static void copyWorldTree(Path source, Path target) throws java.io.IOException {
        Files.createDirectories(target);
        try (var walk = Files.walk(source)) {
            walk.forEach(path -> {
                if (Files.isSymbolicLink(path)) return;
                try {
                    Path out = target.resolve(source.relativize(path).toString());
                    if (Files.isDirectory(path)) {
                        Files.createDirectories(out);
                    } else if (Files.isRegularFile(path)) {
                        Path parent = out.getParent();
                        if (parent != null) Files.createDirectories(parent);
                        Files.copy(path, out, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    }
                } catch (java.io.IOException e) {
                    throw new RuntimeException(e);
                }
            });
        }
    }

    private static void deleteTree(Path dir) {
        if (dir == null || !Files.exists(dir)) return;
        try (var walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (java.io.IOException ignored) {
                }
            });
        } catch (java.io.IOException ignored) {
        }
    }

    private static String extOf(ResourceVersion file) {
        String n = file.fileName == null ? "" : file.fileName;
        int i = n.lastIndexOf('.');
        if (file.resourceType.equals("mod")) return i >= 0 ? n.substring(i + 1) : "jar";
        return i >= 0 ? n.substring(i + 1) : "zip";
    }

    private void collectMissingDependencies(ResourceVersion version, String targetFolder,
                                            java.util.Set<String> visited, List<DepDownload> depFiles,
                                            List<String> unresolvedNames, int depth) {
        if (depth > 32) return; // 防循环依赖
        for (String depId : version.rawDependencies) {
            if (depId == null || depId.trim().isEmpty()) continue;
            String key = info.platform + ":" + depId;
            if (!visited.add(key)) continue;
            try {
                String depName;
                if (info.isCurseForge()) {
                    CurseForge.Project p = depProjectsCf.get(depId);
                    if (p == null) {
                        unresolvedNames.add(depId);
                        continue;
                    }
                    depName = p.name;
                } else {
                    String[] p = depProjects.get(depId);
                    if (p == null) {
                        unresolvedNames.add(depId);
                        continue;
                    }
                    depName = p[0];
                }
                if (isDependencyInstalled(targetFolder, depId, depName)) continue;
                ResourceVersion depVersion = selectDependencyVersion(depId, version, targetFolder);
                if (depVersion == null) {
                    data.log("前置 " + depName + " 没有适用于目标的版本，视为无法解析");
                    unresolvedNames.add(depName);
                    continue;
                }
                boolean exists = false;
                for (DepDownload d : depFiles) {
                    if (d.version.id.equals(depVersion.id)) exists = true;
                }
                if (!exists) depFiles.add(new DepDownload(depName, depVersion));
                collectMissingDependencies(depVersion, targetFolder, visited, depFiles, unresolvedNames, depth + 1);
            } catch (Exception e) {
                data.log("解析前置失败，已跳过：" + depId + " " + Log.describe(e));
            }
        }
    }

    private boolean isDependencyInstalled(String folder, String depId, String depName) {
        try {
            if (folder == null || folder.isEmpty()) return false;
            File dir = new File(folder);
            if (!dir.isDirectory()) return false;
            String slug = "";
            if (info.isCurseForge()) {
                CurseForge.Project p = depProjectsCf.get(depId);
                if (p != null) slug = p.slug;
            } else {
                String[] p = depProjects.get(depId);
                if (p != null) slug = p[1];
            }
            List<String> keys = new ArrayList<>();
            for (String raw : new String[]{slug, depName}) {
                if (raw == null || raw.isEmpty()) continue;
                String k = raw.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", "");
                if (k.length() >= 4) keys.add(k);
            }
            if (keys.isEmpty()) return false;
            File[] files = dir.listFiles();
            if (files == null) return false;
            for (File f : files) {
                String name = f.getName().toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", "");
                for (String k : keys) {
                    if (name.contains(k)) return true;
                }
            }
            return false;
        } catch (Exception e) {
            data.log("检查前置是否已安装失败：" + Log.describe(e));
            return false;
        }
    }

    private ResourceVersion selectDependencyVersion(String depId, ResourceVersion mainFile, String targetFolder) throws Exception {
        List<ResourceVersion> versions = new ArrayList<>();
        if (info.isCurseForge()) {
            for (Object o : CurseForge.projectFiles(Long.parseLong(depId))) {
                ResourceVersion v = ResourceVersion.fromCurseForgeJson(Json.obj(o), expectedType());
                if (!v.downloadUrls.isEmpty()) versions.add(v);
            }
        } else {
            for (Object o : Modrinth.projectVersions(depId)) {
                versions.add(ResourceVersion.fromModrinthJson(Json.obj(o), expectedType()));
            }
        }
        String instanceVanilla = null;
        String instanceLoader = "";
        if (targetFolder != null && !targetFolder.isEmpty()) {
            String absTarget = Paths.get(targetFolder).toAbsolutePath().toString();
            for (Data.Instance ins : data.instances) {
                String modsDir = Paths.get(folderOf(ins), "mods").toAbsolutePath().toString();
                if (modsDir.equals(absTarget)) {
                    instanceVanilla = ins.version;
                    instanceLoader = instanceLoaderKey(ins);
                    break;
                }
            }
        }
        String effectiveLoader = !instanceLoader.isEmpty() ? instanceLoader : mainFile.loaders.isEmpty() ? "" : mainFile.loaders.get(0);
        ResourceVersion best = null;
        for (ResourceVersion v : versions) {
            if (v.downloadUrls.isEmpty()) continue;
            if (!v.loaders.isEmpty() && !effectiveLoader.isEmpty() && !v.loaders.contains(effectiveLoader)) continue;
            boolean ok;
            if (instanceVanilla == null) {
                ok = false;
                for (String gv : v.gameVersions) {
                    if (mainFile.gameVersions.contains(gv)) {
                        ok = true;
                        break;
                    }
                }
            } else {
                ok = versionCompatible(v.gameVersions, instanceVanilla);
            }
            if (!ok) continue;
            if (best == null) {
                best = v;
                continue;
            }
            int rankC = Integer.compare(ResourceVersion.releaseTypeRank(v.releaseType), ResourceVersion.releaseTypeRank(best.releaseType));
            if (rankC < 0 || (rankC == 0 && v.releaseDate.compareToIgnoreCase(best.releaseDate) > 0)) {
                best = v;
            }
        }
        return best;
    }

    private void installModpack(ResourceVersion file) {
        String packName = info.name
                .replaceAll("\\.(zip|rar|mrpack)$", "")
                .replace("\\", "＼").replace("/", "／").replace("|", "｜")
                .replace(":", "：").replace("<", "＜").replace(">", "＞")
                .replace("*", "＊").replace("?", "？").replace("\"", "")
                .replace("： ", "：");
        Dialogs.input(win, "输入版本名称", "", packName, name -> {
            if (name == null || name.trim().isEmpty()) return;
            Modpacks.installFromNetwork(win, file, info, name.trim());
        });
    }

    private String websiteOf() {
        if (info.website != null && !info.website.isEmpty()) return info.website;
        if (info.isCurseForge()) {
            String kind = switch (info.projectType) {
                case "world" -> "worlds";
                case "resourcepack" -> "texture-packs";
                case "shader" -> "shaders";
                case "modpack" -> "modpacks";
                default -> "mc-mods";
            };
            return "https://www.curseforge.com/minecraft/" + kind + "/" + (info.slug.isEmpty() ? info.projectId : info.slug);
        }
        return "https://modrinth.com/" + (info.projectType.isEmpty() ? "mod" : info.projectType) + "/"
                + (info.slug.isEmpty() ? info.projectId : info.slug);
    }

    private void openUrl(String url) {
        try {
            Shell.openUrl(url);
        } catch (Exception e) {
            win.toast("无法打开网页", url, 2);
        }
    }

    private void copyName() {
        String text = info.name + (info.slug.isEmpty() || info.slug.equals(info.name) ? "" : " " + info.slug);
        javafx.scene.input.ClipboardContent cc = new javafx.scene.input.ClipboardContent();
        cc.putString(text);
        javafx.scene.input.Clipboard.getSystemClipboard().setContent(cc);
        win.toast("已复制名称", text, 1);
    }

    private String favoriteType() {
        return info.projectType == null || info.projectType.isEmpty() ? "mod" : info.projectType;
    }

    private String favoriteSlug() {
        return info.slug == null || info.slug.isEmpty() ? info.name : info.slug;
    }

    private Data.Favorite findFavorite() {
        String type = favoriteType();
        String slug = favoriteSlug();
        for (Data.Favorite f : data.favorites) {
            if (f.type.equals(type) && f.slug.equals(slug)) return f;
        }
        return null;
    }

    private boolean favoriteNow() {
        return findFavorite() != null;
    }

    private void toggleFavorite() {
        Data.Favorite existing = findFavorite();
        if (existing != null) {
            data.favorites.remove(existing);
            data.save();
            win.toast("已取消收藏", info.name, 1);
            setButtonText(favButton, "收藏");
        } else {
            Data.Favorite fav = Data.Favorite.of(favoriteType(), favoriteSlug(), info.name, info.desc, info.icon, websiteOf());
            fav.platform = info.platform == null ? "" : info.platform;
            fav.projectId = info.projectId == null ? "" : info.projectId;
            data.favorites.add(fav);
            data.save();
            win.toast("已加入收藏夹", info.name, 1);
            setButtonText(favButton, "取消收藏");
        }
    }

    private void setButtonText(StackPane button, String text) {
        for (Node n : button.getChildren()) {
            if (n instanceof Label l) l.setText(text);
        }
    }

    private Node iconNode(String url, double size) {
        String u = url == null ? "" : url.trim();
        StackPane box = new StackPane();
        box.setMinSize(size, size);
        box.setPrefSize(size, size);
        box.setMaxSize(size, size);
        box.setBackground(Ui.fill(Theme.halfWhite, 8));
        if (!u.startsWith("http")) {
            box.getChildren().add(Ui.image(u.isEmpty() ? "NoIcon.png" : u, size, size, true));
            return box;
        }
        javafx.scene.image.Image cached = RemoteImages.cached(u, size);
        if (cached != null) {
            box.getChildren().add(imageView(cached, size));
            return box;
        }
        box.getChildren().add(Ui.image("NoIcon.png", size, size, true));
        RemoteImages.load(u, size, img -> {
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

    private void openFolderQuiet(Path dir) {
        if (dir == null) return;
        try {
            Shell.openFolder(dir.toString());
        } catch (Exception e) {
            data.log("打开文件夹失败：" + dir + " " + Log.describe(e));
        }
    }

    private static String cap(String s) {
        if (s == null || s.isEmpty()) return s;
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static int distinctCount(List<ResourceVersion> list, java.util.function.Function<ResourceVersion, String> key) {
        List<String> seen = new ArrayList<>();
        for (ResourceVersion v : list) {
            String k = key.apply(v);
            if (!seen.contains(k)) seen.add(k);
        }
        return seen.size();
    }
}
