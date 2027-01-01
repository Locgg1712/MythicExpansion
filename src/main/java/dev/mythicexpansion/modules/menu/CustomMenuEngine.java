package dev.mythicexpansion.modules.menu;

import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.core.scheduler.SchedulerAdapter;
import dev.mythicexpansion.modules.skill.MetaSkillParameterService;
import dev.mythicexpansion.modules.targeter.ConditionExpressionParser;
import dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.bukkit.BukkitAdapter;
import io.lumine.mythic.bukkit.MythicBukkit;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * Loads and renders user-declared YAML custom menus ({@code mxOpenMenu}, {@code /mx menu <id>})
 * with placeholder resolution, inline view/click conditions, MythicSkill callbacks, and commands.
 */
public final class CustomMenuEngine implements Listener {

    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();

    private final VariableResolver variableResolver;
    private final TargeterConditionEvaluator conditionEvaluator;
    private final MetaSkillParameterService skillService;
    private final Logger logger;
    private final Map<String, CustomMenuDefinition> menus = new ConcurrentHashMap<>();
    private final Map<UUID, SchedulerAdapter.CancellableTask> refreshTasks = new ConcurrentHashMap<>();
    private Plugin plugin;
    private SchedulerAdapter schedulerAdapter;

    public static final class CustomMenuHolder implements InventoryHolder {
        private final String menuId;
        private final CustomMenuDefinition definition;
        private final Map<Integer, CustomMenuDefinition.MenuButton> renderedButtons;
        private final SkillMetadata originMeta;
        private Inventory inventory;
        private int currentPage;
        private int frameCounter;

        public CustomMenuHolder(
                String menuId,
                CustomMenuDefinition definition,
                Map<Integer, CustomMenuDefinition.MenuButton> renderedButtons,
                SkillMetadata originMeta
        ) {
            this.menuId = menuId;
            this.definition = definition;
            this.renderedButtons = renderedButtons;
            this.originMeta = originMeta;
        }

        public String getMenuId() { return menuId; }
        public CustomMenuDefinition getDefinition() { return definition; }
        public Map<Integer, CustomMenuDefinition.MenuButton> getRenderedButtons() { return renderedButtons; }
        public SkillMetadata getOriginMeta() { return originMeta; }
        public int getCurrentPage() { return currentPage; }
        public void setCurrentPage(int page) { this.currentPage = Math.max(0, page); }
        public int nextFrame() { return frameCounter++; }
        public int getFrameCounter() { return frameCounter; }

        void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    public CustomMenuEngine(
            VariableResolver variableResolver,
            TargeterConditionEvaluator conditionEvaluator,
            MetaSkillParameterService skillService,
            Logger logger
    ) {
        this.variableResolver = variableResolver;
        this.conditionEvaluator = conditionEvaluator;
        this.skillService = skillService;
        this.logger = logger;
    }

    public void setSchedulerAdapter(Plugin plugin, SchedulerAdapter schedulerAdapter) {
        this.plugin = plugin;
        this.schedulerAdapter = schedulerAdapter;
    }

    public void setSchedulerAdapter(SchedulerAdapter schedulerAdapter) {
        this.schedulerAdapter = schedulerAdapter;
    }

    /**
     * Pure testable helper cycling through optional material animation frames.
     */
    public static String resolveAnimatedMaterial(String baseMaterial, List<String> frames, int frameTick) {
        if (frames == null || frames.isEmpty()) {
            return baseMaterial == null || baseMaterial.isBlank() ? "STONE" : baseMaterial;
        }
        int idx = Math.floorMod(frameTick, frames.size());
        String chosen = frames.get(idx);
        return (chosen == null || chosen.isBlank()) ? baseMaterial : chosen.trim().toUpperCase(Locale.ROOT);
    }

    /**
     * Pure testable helper computing the next menu page index from a navigation action ({@code next}/{@code prev}).
     */
    public static int computeNextPage(int currentPage, int maxPage, String action) {
        int safeMax = Math.max(0, maxPage);
        int cur = Math.max(0, Math.min(safeMax, currentPage));
        if (action == null) return cur;
        String norm = action.trim().toLowerCase(Locale.ROOT);
        if (norm.startsWith("page:")) {
            try {
                int target = Integer.parseInt(norm.substring(5).trim());
                return Math.max(0, Math.min(safeMax, target));
            } catch (NumberFormatException ignored) {
                return cur;
            }
        }
        return switch (norm) {
            case "next", "forward" -> Math.min(safeMax, cur + 1);
            case "prev", "previous", "back" -> Math.max(0, cur - 1);
            default -> cur;
        };
    }

    /**
     * Parses a single menu definition from YAML. Supports either top-level menu fields or nested sections.
     */
    public static CustomMenuDefinition parseMenuYaml(String id, YamlConfiguration yaml) {
        ConfigurationSection root = yaml;
        String effectiveId = id;
        if (yaml.isConfigurationSection("menu") && !yaml.contains("title") && !yaml.contains("buttons") && !yaml.contains("items")) {
            root = yaml.getConfigurationSection("menu");
            if (root != null && root.contains("id")) {
                effectiveId = root.getString("id", id);
            }
        } else if (yaml.contains("id")) {
            effectiveId = yaml.getString("id", id);
        }

        if (root == null) {
            return new CustomMenuDefinition(effectiveId, effectiveId, 3, "", " ", Map.of());
        }

        String title = root.getString("title", root.getString("display", effectiveId));
        int rows = root.getInt("rows", 3);
        if (root.contains("size") && !root.contains("rows")) {
            rows = Math.max(1, (int) Math.ceil(root.getInt("size", 27) / 9.0));
        }
        int refreshTicks = root.getInt("refresh-interval-ticks", root.getInt("refresh", 0));

        String fillMaterial = "";
        String fillName = " ";
        if (root.isConfigurationSection("fill")) {
            ConfigurationSection fill = root.getConfigurationSection("fill");
            if (fill != null) {
                fillMaterial = fill.getString("material", "");
                fillName = fill.getString("name", " ");
            }
        } else {
            fillMaterial = root.getString("fill-material", root.getString("fill", ""));
            fillName = root.getString("fill-name", " ");
        }

        Map<Integer, CustomMenuDefinition.MenuButton> buttons = new LinkedHashMap<>();
        ConfigurationSection btnSection = root.getConfigurationSection("buttons");
        if (btnSection == null) {
            btnSection = root.getConfigurationSection("items");
        }
        if (btnSection != null) {
            int autoIdx = 0;
            for (String key : btnSection.getKeys(false)) {
                ConfigurationSection b = btnSection.getConfigurationSection(key);
                if (b == null) continue;
                int slot = b.getInt("slot", parseSlotKey(key, -1));
                if (slot < 0 || slot >= 54) continue;
                String mat = b.getString("material", "STONE");
                int amount = b.getInt("amount", 1);
                String name = b.getString("name", b.getString("display", ""));
                List<String> staticLore = new ArrayList<>();
                List<CustomMenuDefinition.ConditionalLoreLine> condLore = new ArrayList<>();
                for (String rawLine : b.getStringList("lore")) {
                    if (rawLine != null && rawLine.startsWith("?") && rawLine.contains("::")) {
                        int sep = rawLine.indexOf("::");
                        condLore.add(new CustomMenuDefinition.ConditionalLoreLine(
                                rawLine.substring(1, sep).trim(),
                                rawLine.substring(sep + 2)
                        ));
                    } else {
                        staticLore.add(rawLine);
                    }
                }
                ConfigurationSection loreSections = b.getConfigurationSection("lore-sections");
                if (loreSections != null) {
                    for (String secKey : loreSections.getKeys(false)) {
                        ConfigurationSection ls = loreSections.getConfigurationSection(secKey);
                        if (ls == null) continue;
                        String secCond = ls.getString("conditions", ls.getString("condition", "true"));
                        for (String secLine : ls.getStringList("lines")) {
                            condLore.add(new CustomMenuDefinition.ConditionalLoreLine(secCond, secLine));
                        }
                    }
                }
                int cmd = b.getInt("custom-model-data", b.getInt("model-data", 0));
                boolean enchanted = b.getBoolean("enchanted", b.getBoolean("glow", false));
                String viewCond = b.getString("view-conditions", b.getString("viewConditions", ""));
                String clickCond = b.getString("click-conditions", b.getString("clickConditions", ""));
                String onClickSkill = b.getString("on-click-skill", b.getString("onClickSkill", b.getString("skill", "")));
                String onRightClickSkill = b.getString("on-right-click-skill", b.getString("onRightClickSkill", ""));
                List<String> cmds = new ArrayList<>(b.getStringList("commands"));
                String singleCmd = b.getString("command", "");
                if (!singleCmd.isBlank() && cmds.isEmpty()) {
                    cmds.add(singleCmd);
                }
                boolean closeOnClick = b.getBoolean("close-on-click", b.getBoolean("closeOnClick", false));
                int page = b.getInt("page", 0);
                List<String> frames = new ArrayList<>(b.getStringList("frames"));
                String clickSound = b.getString("click-sound", b.getString("clickSound", ""));
                String pageAction = b.getString("page-action", b.getString("pageAction", ""));
                int mapKey = buttons.containsKey(slot) ? (1000 + (autoIdx++)) : slot;
                buttons.put(mapKey, new CustomMenuDefinition.MenuButton(
                        slot, mat, amount, name, staticLore, cmd, enchanted,
                        viewCond, clickCond, onClickSkill, onRightClickSkill, cmds, closeOnClick, condLore,
                        page, frames, clickSound, pageAction
                ));
            }
        }

        return new CustomMenuDefinition(effectiveId, title, rows, fillMaterial, fillName, buttons, refreshTicks);
    }

    /**
     * Pure testable helper resolving static lore + conditional lore template lines.
     */
    public static List<String> resolveConditionalLore(
            List<String> staticLore,
            List<CustomMenuDefinition.ConditionalLoreLine> conditionalLore,
            java.util.function.Predicate<String> conditionTester
    ) {
        List<String> out = new ArrayList<>();
        if (staticLore != null) {
            out.addAll(staticLore);
        }
        if (conditionalLore != null) {
            for (CustomMenuDefinition.ConditionalLoreLine entry : conditionalLore) {
                if (entry.condition().isBlank() || conditionTester == null || conditionTester.test(entry.condition())) {
                    out.add(entry.text());
                }
            }
        }
        return out;
    }

    public int loadFromDirectory(Path dir) {
        return loadFromDirectory(dir, false);
    }

    public int loadFromDirectory(Path dir, boolean createExample) {
        menus.clear();
        if (dir == null) {
            return 0;
        }
        try {
            if (!Files.exists(dir)) {
                Files.createDirectories(dir);
                if (createExample) {
                    writeStarterExample(dir.resolve("example_menu.yml"));
                }
            }
        } catch (IOException ex) {
            if (logger != null) {
                logger.warning("[CustomMenu] Could not create menus directory " + dir + ": " + ex.getMessage());
            }
            return 0;
        }

        int loaded = 0;
        try (Stream<Path> stream = Files.walk(dir)) {
            List<Path> files = stream
                    .filter(p -> Files.isRegularFile(p))
                    .filter(p -> {
                        String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
                        return n.endsWith(".yml") || n.endsWith(".yaml");
                    })
                    .sorted()
                    .toList();
            for (Path file : files) {
                String base = file.getFileName().toString();
                int dot = base.lastIndexOf('.');
                String id = (dot > 0 ? base.substring(0, dot) : base).toLowerCase(Locale.ROOT);
                try {
                    YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file.toFile());
                    CustomMenuDefinition def = parseMenuYaml(id, yaml);
                    menus.put(def.id(), def);
                    loaded++;
                } catch (Exception ex) {
                    if (logger != null) {
                        logger.warning("[CustomMenu] Failed to load " + file + ": " + ex.getMessage());
                    }
                }
            }
        } catch (IOException ex) {
            if (logger != null) {
                logger.warning("[CustomMenu] Failed scanning menus directory " + dir + ": " + ex.getMessage());
            }
        }
        return loaded;
    }

    public void registerMenu(CustomMenuDefinition definition) {
        if (definition != null) {
            menus.put(definition.id(), definition);
        }
    }

    public Optional<CustomMenuDefinition> getMenu(String menuId) {
        if (menuId == null || menuId.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(menus.get(menuId.trim().toLowerCase(Locale.ROOT)));
    }

    public Set<String> listMenuIds() {
        return Collections.unmodifiableSet(new TreeSet<>(menus.keySet()));
    }

    public void clear() {
        menus.clear();
    }

    public boolean openMenu(Player player, String menuId, SkillMetadata optionalMeta) {
        if (player == null || !player.isOnline()) {
            return false;
        }
        Optional<CustomMenuDefinition> opt = getMenu(menuId);
        if (opt.isEmpty()) {
            return false;
        }
        CustomMenuDefinition def = opt.get();
        cancelRefresh(player.getUniqueId());
        VariableContext ctx = buildContext(player, optionalMeta);

        String resolvedTitle = resolveText(def.title(), ctx, player);
        Map<Integer, CustomMenuDefinition.MenuButton> visibleButtons = new ConcurrentHashMap<>();
        CustomMenuHolder holder = new CustomMenuHolder(def.id(), def, visibleButtons, optionalMeta);
        Inventory inv = Bukkit.createInventory(holder, def.size(), parseComponent(resolvedTitle));
        holder.setInventory(inv);

        renderInto(inv, holder, player);
        player.openInventory(inv);

        if (def.refreshIntervalTicks() > 0 && schedulerAdapter != null && plugin != null && plugin.isEnabled()) {
            long period = def.refreshIntervalTicks();
            SchedulerAdapter.CancellableTask task = schedulerAdapter.runAtEntityRepeating(plugin, player, () -> {
                if (!player.isOnline() || player.getOpenInventory().getTopInventory().getHolder() != holder) {
                    cancelRefresh(player.getUniqueId());
                    return;
                }
                renderInto(inv, holder, player);
            }, period, period);
            refreshTasks.put(player.getUniqueId(), task);
        }
        return true;
    }

    private void renderInto(Inventory inv, CustomMenuHolder holder, Player player) {
        CustomMenuDefinition def = holder.getDefinition();
        VariableContext ctx = buildContext(player, holder.getOriginMeta());
        int frameTick = holder.nextFrame();
        int curPage = holder.getCurrentPage();
        inv.clear();
        holder.getRenderedButtons().clear();

        if (!def.fillMaterial().isBlank()) {
            Material fillMat = parseMaterial(def.fillMaterial(), Material.GRAY_STAINED_GLASS_PANE);
            ItemStack filler = new ItemStack(fillMat);
            ItemMeta fillerMeta = filler.getItemMeta();
            if (fillerMeta != null) {
                fillerMeta.displayName(parseComponent(resolveText(def.fillName(), ctx, player)));
                filler.setItemMeta(fillerMeta);
            }
            for (int i = 0; i < def.size(); i++) {
                inv.setItem(i, filler);
            }
        }

        for (CustomMenuDefinition.MenuButton btn : def.buttons().values()) {
            int slot = btn.slot();
            if (slot < 0 || slot >= def.size()) continue;
            if (btn.page() >= 0 && btn.page() != curPage) {
                continue;
            }
            if (!btn.viewConditions().isBlank() && !evaluateCondition(btn.viewConditions(), player, ctx)) {
                continue;
            }
            ItemStack stack = buildButtonItem(btn, ctx, player, frameTick);
            inv.setItem(slot, stack);
            holder.getRenderedButtons().put(slot, btn);
        }
    }

    public void cancelRefresh(UUID playerId) {
        if (playerId == null) {
            return;
        }
        SchedulerAdapter.CancellableTask task = refreshTasks.remove(playerId);
        if (task != null) {
            task.cancel();
        }
    }

    public int getActiveRefreshCount() {
        return refreshTasks.size();
    }

    public void shutdown() {
        for (SchedulerAdapter.CancellableTask task : refreshTasks.values()) {
            task.cancel();
        }
        refreshTasks.clear();
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof CustomMenuHolder) {
            cancelRefresh(event.getPlayer().getUniqueId());
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        cancelRefresh(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof CustomMenuHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        int rawSlot = event.getRawSlot();
        if (rawSlot < 0 || rawSlot >= holder.getDefinition().size()) {
            return;
        }
        CustomMenuDefinition.MenuButton btn = holder.getRenderedButtons().get(rawSlot);
        if (btn == null) {
            return;
        }

        VariableContext ctx = buildContext(player, holder.getOriginMeta());
        if (!btn.clickConditions().isBlank() && !evaluateCondition(btn.clickConditions(), player, ctx)) {
            return;
        }

        if (!btn.clickSound().isBlank()) {
            try {
                String sound = btn.clickSound().toLowerCase(Locale.ROOT).replace('_', '.');
                player.playSound(player.getLocation(), sound, 1.0f, 1.0f);
            } catch (Throwable ignored) {}
        }

        if (!btn.pageAction().isBlank()) {
            int maxPage = holder.getDefinition().buttons().values().stream()
                    .mapToInt(CustomMenuDefinition.MenuButton::page)
                    .max().orElse(0);
            int nextPage = computeNextPage(holder.getCurrentPage(), maxPage, btn.pageAction());
            if (nextPage != holder.getCurrentPage()) {
                holder.setCurrentPage(nextPage);
                renderInto(holder.getInventory(), holder, player);
            }
            return;
        }

        boolean rightClick = event.getClick() == ClickType.RIGHT || event.getClick() == ClickType.SHIFT_RIGHT;
        String skillName = (rightClick && !btn.onRightClickSkill().isBlank())
                ? btn.onRightClickSkill()
                : btn.onClickSkill();

        if (!skillName.isBlank() && skillService != null && holder.getOriginMeta() != null) {
            AbstractEntity absPlayer = BukkitAdapter.adapt(player);
            skillService.invokeSkill(
                    skillName,
                    holder.getOriginMeta(),
                    absPlayer,
                    absPlayer != null ? absPlayer.getLocation() : null,
                    Map.of("menu_id", holder.getMenuId(), "menu_slot", String.valueOf(rawSlot)),
                    true,
                    null
            );
        }

        for (String cmd : btn.commands()) {
            dispatchCommand(player, cmd, ctx);
        }

        if (btn.closeOnClick()) {
            player.closeInventory();
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof CustomMenuHolder) {
            event.setCancelled(true);
        }
    }

    private ItemStack buildButtonItem(CustomMenuDefinition.MenuButton btn, VariableContext ctx, Player player, int frameTick) {
        String matName = resolveAnimatedMaterial(btn.material(), btn.frames(), frameTick);
        Material mat = parseMaterial(matName, Material.STONE);
        ItemStack stack = new ItemStack(mat, btn.amount());
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            if (!btn.name().isBlank()) {
                meta.displayName(parseComponent(resolveText(btn.name(), ctx, player)));
            }
            List<String> resolvedLore = resolveConditionalLore(
                    btn.lore(), btn.conditionalLore(), c -> evaluateCondition(c, player, ctx)
            );
            if (!resolvedLore.isEmpty()) {
                List<Component> loreLines = new ArrayList<>(resolvedLore.size());
                for (String line : resolvedLore) {
                    loreLines.add(parseComponent(resolveText(line, ctx, player)));
                }
                meta.lore(loreLines);
            }
            if (btn.customModelData() > 0) {
                meta.setCustomModelData(btn.customModelData());
            }
            if (btn.enchanted()) {
                meta.setEnchantmentGlintOverride(true);
            }
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private boolean evaluateCondition(String raw, Player player, VariableContext ctx) {
        if (conditionEvaluator == null || raw == null || raw.isBlank()) {
            return true;
        }
        ConditionExpressionParser.ConditionNode node = ConditionExpressionParser.parse(raw);
        TargeterConditionEvaluator.EntityEvalContext evalCtx = new TargeterConditionEvaluator.EntityEvalContext(
                player, player.getLocation(), ctx, CustomMenuEngine::isMythicMob
        );
        return conditionEvaluator.testEntity(node, evalCtx);
    }

    private VariableContext buildContext(Player player, SkillMetadata meta) {
        AbstractEntity adapted = safeAdapt(player);
        return MythicMobsContextBuilder.fromSkillMetadata(meta, adapted);
    }

    private String resolveText(String raw, VariableContext ctx, Player player) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        String text = raw.replace("<player>", player.getName())
                .replace("<player.name>", player.getName())
                .replace("<player.uuid>", player.getUniqueId().toString());
        return variableResolver != null ? variableResolver.resolveString(text, ctx) : text;
    }

    private void dispatchCommand(Player player, String rawCmd, VariableContext ctx) {
        if (rawCmd == null || rawCmd.isBlank()) {
            return;
        }
        String resolved = resolveText(rawCmd.trim(), ctx, player);
        if (resolved.toLowerCase(Locale.ROOT).startsWith("console:")) {
            String cmd = resolved.substring("console:".length()).trim();
            if (!cmd.isEmpty()) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
            }
        } else {
            String cmd = resolved.startsWith("/") ? resolved.substring(1) : resolved;
            if (!cmd.isEmpty()) {
                player.performCommand(cmd);
            }
        }
    }

    public static Component parseComponent(String text) {
        if (text == null || text.isEmpty()) {
            return Component.empty().decoration(TextDecoration.ITALIC, false);
        }
        Component comp;
        if (text.indexOf('<') >= 0 && text.indexOf('>') > text.indexOf('<') && text.indexOf('&') < 0) {
            try {
                comp = MINI_MESSAGE.deserialize(text);
            } catch (Throwable ignored) {
                comp = LEGACY.deserialize(text);
            }
        } else {
            comp = LEGACY.deserialize(text);
        }
        return comp.decoration(TextDecoration.ITALIC, false);
    }

    private static Material parseMaterial(String name, Material fallback) {
        if (name == null || name.isBlank()) {
            return fallback;
        }
        Material mat = Material.matchMaterial(name.trim());
        return mat != null ? mat : fallback;
    }

    private static int parseSlotKey(String key, int fallback) {
        try {
            return Integer.parseInt(key.trim());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static AbstractEntity safeAdapt(Entity entity) {
        try {
            return BukkitAdapter.adapt(entity);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean isMythicMob(Entity e) {
        try {
            return MythicBukkit.inst() != null && MythicBukkit.inst().getMobManager().isMythicMob(e);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void writeStarterExample(Path file) throws IOException {
        String sample = """
                id: example_menu
                title: "<gold><bold>MythicExpansion Custom Menu</bold></gold>"
                rows: 3
                fill:
                  material: GRAY_STAINED_GLASS_PANE
                  name: " "
                buttons:
                  info:
                    slot: 11
                    material: BOOK
                    name: "<aqua>Welcome, <player>!</aqua>"
                    lore:
                      - "<gray>Edit menus under plugins/MythicExpansion/menus/</gray>"
                      - "<gray>Reload with /mx reload</gray>"
                    close-on-click: false
                  action:
                    slot: 15
                    material: DIAMOND_SWORD
                    name: "<green>Test Action</green>"
                    lore:
                      - "<gray>Click to run a command</gray>"
                    enchanted: true
                    commands:
                      - "console:say <player> clicked the example menu button!"
                    close-on-click: true
                """;
        Files.writeString(file, sample, StandardCharsets.UTF_8);
    }
}
