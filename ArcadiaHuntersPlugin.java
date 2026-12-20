package pl.arcadia.hunters;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Ravager;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ArcadiaHuntersPlugin extends org.bukkit.plugin.java.JavaPlugin implements Listener {
    private static final String SHADOW_WORLD_NAME = "KrainaCieni";
    private static final String MENU_TITLE = "Amulet Światła — Kamienie";

    private NamespacedKey itemTypeKey;
    private NamespacedKey mobTypeKey;
    private NamespacedKey heartStoneKey;
    private NamespacedKey eyeStoneKey;
    private NamespacedKey killaheadStoneKey;

    private final Map<UUID, ItemStack[]> armorBackups = new HashMap<>();
    private final Map<UUID, Map<PotionEffectType, PotionEffect>> effectBackups = new HashMap<>();
    private final Set<UUID> restoreAfterRespawn = new HashSet<>();
    private final Map<UUID, Long> portalCooldowns = new HashMap<>();
    private final Map<String, String> portalLinks = new HashMap<>();
    private File portalsFile;
    private YamlConfiguration portalsConfig;

    @Override
    public void onEnable() {
        itemTypeKey = new NamespacedKey(this, "item_type");
        mobTypeKey = new NamespacedKey(this, "toa_mob");
        heartStoneKey = new NamespacedKey(this, "stone_heart");
        eyeStoneKey = new NamespacedKey(this, "stone_eye");
        killaheadStoneKey = new NamespacedKey(this, "stone_killahead");

        portalsFile = new File(getDataFolder(), "portals.yml");
        if (!getDataFolder().exists() && !getDataFolder().mkdirs()) {
            getLogger().warning("Could not create plugin data folder.");
        }
        portalsConfig = YamlConfiguration.loadConfiguration(portalsFile);
        loadPortalLinks();
        Bukkit.getPluginManager().registerEvents(this, this);
        getLogger().info("ArcadiaHunters enabled for Paper 1.21.11.");
    }

    @Override
    public void onDisable() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (armorBackups.containsKey(player.getUniqueId())) restoreTransformation(player);
        }
        savePortalLinks();
    }

    // ------------------------- Commands -------------------------

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            sendHelp(sender);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        boolean adminAction = List.of("give", "bridge", "shadow", "spawn", "goblins", "reload").contains(sub);
        if (adminAction && !sender.hasPermission("arcadiahunters.admin")) {
            sender.sendMessage("Nie masz uprawnień do tej komendy.");
            return true;
        }
        if (sub.equals("give")) {
            if (!(sender instanceof Player) && args.length < 3) {
                sender.sendMessage("Usage: /toa give <amulet|heartstone|eye|killahead>");
                return true;
            }
            Player target = args.length >= 3 ? Bukkit.getPlayerExact(args[2]) : (sender instanceof Player p ? p : null);
            if (target == null) {
                sender.sendMessage("Podaj online gracza: /toa give <przedmiot> <gracz>");
                return true;
            }
            if (args.length < 2) {
                sender.sendMessage("Użycie: /toa give <amulet|heartstone|eye|killahead> [gracz]");
                return true;
            }
            ItemStack item = createNamedItem(args[1]);
            if (item == null) {
                sender.sendMessage("Nieznany przedmiot. Dostępne: amulet, heartstone, eye, killahead.");
                return true;
            }
            Map<Integer, ItemStack> leftovers = target.getInventory().addItem(item);
            leftovers.values().forEach(stack -> target.getWorld().dropItemNaturally(target.getLocation(), stack));
            target.sendMessage(Component.text("Otrzymano: " + plainName(item), NamedTextColor.AQUA));
            sender.sendMessage("Dodano przedmiot graczowi " + target.getName() + ".");
            return true;
        }

        if (sub.equals("transform") || sub.equals("untransform")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Ta komenda jest tylko dla gracza.");
                return true;
            }
            if (sub.equals("transform")) {
                if (!hasAmulet(player)) {
                    player.sendMessage(Component.text("Potrzebujesz Amuletu Światła.", NamedTextColor.RED));
                    return true;
                }
                transform(player);
            } else restoreTransformation(player);
            return true;
        }

        if (sub.equals("bridge")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Most można zbudować komendą z poziomu gracza: /toa bridge");
                return true;
            }
            buildKillaheadBridge(player);
            return true;
        }

        if (sub.equals("shadow")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Ta komenda jest tylko dla gracza.");
                return true;
            }
            World shadow = getOrCreateShadowWorld();
            player.teleport(shadow.getSpawnLocation());
            player.sendMessage(Component.text("Przeniesiono do Krainy Cieni.", NamedTextColor.DARK_PURPLE));
            return true;
        }

        if (sub.equals("spawn")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Ta komenda jest tylko dla gracza.");
                return true;
            }
            if (args.length < 2) {
                sender.sendMessage("Użycie: /toa spawn <gunmar|goblin>");
                return true;
            }
            spawnNamedMob(player.getLocation(), args[1]);
            return true;
        }

        if (sub.equals("goblins")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Ta komenda jest tylko dla gracza.");
                return true;
            }
            int amount = 3;
            if (args.length >= 2) {
                try {
                    amount = Integer.parseInt(args[1]);
                } catch (NumberFormatException ex) {
                    sender.sendMessage("Podaj liczbę od 1 do 20.");
                    return true;
                }
            }
            amount = Math.max(1, Math.min(20, amount));
            for (int i = 0; i < amount; i++) {
                Location at = player.getLocation().clone().add((Math.random() * 8) - 4, 0, (Math.random() * 8) - 4);
                at.setY(at.getWorld().getHighestBlockYAt(at) + 1);
                spawnGoblin(at);
            }
            player.sendMessage(Component.text("Przywołano gobliny: " + amount, NamedTextColor.DARK_GREEN));
            return true;
        }

        if (sub.equals("reload")) {
            reloadConfig();
            loadPortalLinks();
            sender.sendMessage("ArcadiaHunters: konfiguracja odświeżona.");
            return true;
        }

        sendHelp(sender);
        return true;
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(Component.text("══ ArcadiaHunters ══", NamedTextColor.GOLD));
        sender.sendMessage(Component.text("/toa give amulet [gracz]", NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("/toa give heartstone|eye|killahead [gracz]", NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("PPM amuletem = transformacja; Shift+PPM = menu kamieni", NamedTextColor.AQUA));
        sender.sendMessage(Component.text("/toa transform  |  /toa untransform", NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("/toa bridge  |  /toa shadow", NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("/toa spawn gunmar|goblin  |  /toa goblins [1-20]", NamedTextColor.YELLOW));
    }

    // ------------------------- Items and amulet -------------------------

    private ItemStack createNamedItem(String id) {
        String key = id.toLowerCase(Locale.ROOT);
        return switch (key) {
            case "amulet" -> taggedItem(Material.NAUTILUS_SHELL, "amulet", "Amulet Światła",
                    List.of("PPM: przemiana w Łowcę Trolli", "Shift+PPM: menu Kamieni Triumbricznych"), NamedTextColor.AQUA);
            case "heartstone" -> taggedItem(Material.HEART_OF_THE_SEA, "heartstone", "Kamień Heartstone",
                    List.of("Włóż do amuletu, aby odblokować regenerację."), NamedTextColor.LIGHT_PURPLE);
            case "eye" -> taggedItem(Material.ENDER_EYE, "eye", "Oko Gunmara",
                    List.of("Włóż do amuletu, aby widzieć w ciemności i poruszać się szybciej."), NamedTextColor.DARK_PURPLE);
            case "killahead" -> taggedItem(Material.CRYING_OBSIDIAN, "killahead", "Kamień Killahead",
                    List.of("Włóż do amuletu, aby zyskać odporność na ogień i wyższy skok."), NamedTextColor.RED);
            default -> null;
        };
    }

    private ItemStack taggedItem(Material material, String id, String name, List<String> loreLines, NamedTextColor color) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(name, color));
        List<Component> lore = new ArrayList<>();
        loreLines.forEach(line -> lore.add(Component.text(line, NamedTextColor.GRAY)));
        meta.lore(lore);
        meta.getPersistentDataContainer().set(itemTypeKey, PersistentDataType.STRING, id);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        item.setItemMeta(meta);
        return item;
    }

    private String plainName(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta != null && meta.hasDisplayName()) return meta.getDisplayName();
        return item.getType().name();
    }

    private String getItemType(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(itemTypeKey, PersistentDataType.STRING);
    }

    @EventHandler
    public void onAmuletUse(PlayerInteractEvent event) {
        if (event.getHand() == null || event.getHand().name().equals("OFF_HAND")) return;
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack item = event.getItem();
        if (!"amulet".equals(getItemType(item))) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (player.isSneaking()) openAmuletMenu(player);
        else if (armorBackups.containsKey(player.getUniqueId())) restoreTransformation(player);
        else transform(player);
    }

    private boolean hasAmulet(Player player) {
        for (ItemStack item : player.getInventory().getContents()) {
            if ("amulet".equals(getItemType(item))) return true;
        }
        return false;
    }

    private void transform(Player player) {
        if (armorBackups.containsKey(player.getUniqueId())) {
            player.sendMessage("Już jesteś przemieniony.");
            return;
        }
        PlayerInventory inv = player.getInventory();
        ItemStack[] oldArmor = cloneItems(inv.getArmorContents());
        armorBackups.put(player.getUniqueId(), oldArmor);
        Map<PotionEffectType, PotionEffect> oldEffects = new HashMap<>();
        for (PotionEffectType type : transformationEffectTypes()) {
            PotionEffect previous = player.getPotionEffect(type);
            if (previous != null) oldEffects.put(type, previous);
        }
        effectBackups.put(player.getUniqueId(), oldEffects);
        inv.setArmorContents(new ItemStack[]{
                armorPiece(Material.DIAMOND_BOOTS, "Buty Łowcy Trolli"),
                armorPiece(Material.DIAMOND_LEGGINGS, "Nogawice Łowcy Trolli"),
                armorPiece(Material.DIAMOND_CHESTPLATE, "Napierśnik Łowcy Trolli"),
                armorPiece(Material.DIAMOND_HELMET, "Hełm Łowcy Trolli")
        });
        applyTransformationPowers(player);
        player.getWorld().spawnParticle(org.bukkit.Particle.END_ROD, player.getLocation().add(0, 1, 0), 35, 0.6, 0.8, 0.6, 0.02);
        player.playSound(player.getLocation(), org.bukkit.Sound.ITEM_TOTEM_USE, 0.8f, 1.3f);
        player.sendTitle("§bŁOWCA TROLLI", "§fAmulet Światła wybrał Ciebie", 5, 50, 15);
        player.sendMessage(Component.text("Transformacja aktywna! Shift+PPM amuletem, aby użyć Kamieni Triumbricznych.", NamedTextColor.AQUA));
    }

    private ItemStack armorPiece(Material material, String name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(name, NamedTextColor.AQUA));
        meta.setUnbreakable(true);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_UNBREAKABLE);
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack[] cloneItems(ItemStack[] items) {
        ItemStack[] copy = new ItemStack[items.length];
        for (int i = 0; i < items.length; i++) copy[i] = items[i] == null ? null : items[i].clone();
        return copy;
    }

    private void applyTransformationPowers(Player player) {
        int duration = 20 * 60 * 60;
        player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, duration, 0, false, false, true));
        player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, duration, 0, false, false, true));
        player.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, duration, 0, false, false, true));
        PersistentDataContainer pdc = player.getPersistentDataContainer();
        if (pdc.has(heartStoneKey, PersistentDataType.BYTE)) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, duration, 1, false, false, true));
            player.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, duration, 0, false, false, true));
        }
        if (pdc.has(eyeStoneKey, PersistentDataType.BYTE)) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, duration, 0, false, false, true));
            player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, duration, 1, false, false, true));
        }
        if (pdc.has(killaheadStoneKey, PersistentDataType.BYTE)) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, duration, 0, false, false, true));
            player.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, duration, 1, false, false, true));
        }
    }

    private void restoreTransformation(Player player) {
        ItemStack[] old = armorBackups.remove(player.getUniqueId());
        if (old == null) {
            player.sendMessage("Nie jesteś aktualnie przemieniony.");
            return;
        }
        player.getInventory().setArmorContents(cloneItems(old));
        removeTransformationEffects(player);
        Map<PotionEffectType, PotionEffect> oldEffects = effectBackups.remove(player.getUniqueId());
        if (oldEffects != null) oldEffects.values().forEach(player::addPotionEffect);
        player.getWorld().spawnParticle(org.bukkit.Particle.CLOUD, player.getLocation().add(0, 1, 0), 18, 0.4, 0.5, 0.4, 0.01);
        player.sendMessage(Component.text("Wróciłeś do normalnej postaci.", NamedTextColor.GRAY));
    }

    private List<PotionEffectType> transformationEffectTypes() {
        return List.of(PotionEffectType.SPEED, PotionEffectType.RESISTANCE,
                PotionEffectType.JUMP_BOOST, PotionEffectType.REGENERATION, PotionEffectType.ABSORPTION,
                PotionEffectType.NIGHT_VISION, PotionEffectType.FIRE_RESISTANCE);
    }

    private void removeTransformationEffects(Player player) {
        for (PotionEffectType type : transformationEffectTypes()) player.removePotionEffect(type);
    }

    // ------------------------- Triumbric stone menu -------------------------

    private static final class AmuletMenuHolder implements InventoryHolder {
        private Inventory inventory;
        @Override public Inventory getInventory() { return inventory; }
    }

    private void openAmuletMenu(Player player) {
        AmuletMenuHolder holder = new AmuletMenuHolder();
        Inventory inv = Bukkit.createInventory(holder, 27, Component.text(MENU_TITLE, NamedTextColor.DARK_AQUA));
        holder.inventory = inv;
        ItemStack filler = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta fillerMeta = filler.getItemMeta();
        fillerMeta.displayName(Component.text(" "));
        filler.setItemMeta(fillerMeta);
        for (int i = 0; i < inv.getSize(); i++) inv.setItem(i, filler);
        inv.setItem(11, menuStone(Material.HEART_OF_THE_SEA, "Kamień Heartstone", "Odblokowuje regenerację i dodatkową osłonę.", hasStone(player, heartStoneKey)));
        inv.setItem(13, menuStone(Material.ENDER_EYE, "Oko Gunmara", "Odblokowuje noktowizję i większą szybkość.", hasStone(player, eyeStoneKey)));
        inv.setItem(15, menuStone(Material.CRYING_OBSIDIAN, "Kamień Killahead", "Odblokowuje odporność na ogień i wyższy skok.", hasStone(player, killaheadStoneKey)));
        inv.setItem(22, menuStone(Material.AMETHYST_SHARD, "Jak używać?", "Kliknij kamień, mając go w ekwipunku.", false));
        player.openInventory(inv);
    }

    private ItemStack menuStone(Material material, String name, String description, boolean inserted) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(name, inserted ? NamedTextColor.GREEN : NamedTextColor.LIGHT_PURPLE));
        meta.lore(List.of(
                Component.text(description, NamedTextColor.GRAY),
                Component.text(inserted ? "Status: osadzony" : "Status: nieosadzony", inserted ? NamedTextColor.GREEN : NamedTextColor.RED)
        ));
        item.setItemMeta(meta);
        return item;
    }

    private boolean hasStone(Player player, NamespacedKey key) {
        return player.getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof AmuletMenuHolder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;
        int slot = event.getRawSlot();
        NamespacedKey key = switch (slot) {
            case 11 -> heartStoneKey;
            case 13 -> eyeStoneKey;
            case 15 -> killaheadStoneKey;
            default -> null;
        };
        if (key == null) return;
        if (hasStone(player, key)) {
            player.sendMessage(Component.text("Ten kamień jest już osadzony w amulecie.", NamedTextColor.YELLOW));
            return;
        }
        String itemId = key.equals(heartStoneKey) ? "heartstone" : key.equals(eyeStoneKey) ? "eye" : "killahead";
        if (!removeOneTaggedItem(player, itemId)) {
            player.sendMessage(Component.text("Nie masz tego kamienia w ekwipunku.", NamedTextColor.RED));
            return;
        }
        player.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        player.sendMessage(Component.text("Kamień został osadzony w Amulecie Światła!", NamedTextColor.GREEN));
        openAmuletMenu(player);
        if (armorBackups.containsKey(player.getUniqueId())) {
            removeTransformationEffects(player);
            applyTransformationPowers(player);
        }
    }

    private boolean removeOneTaggedItem(Player player, String id) {
        PlayerInventory inv = player.getInventory();
        for (int slot = 0; slot < inv.getSize(); slot++) {
            ItemStack item = inv.getItem(slot);
            if (id.equals(getItemType(item))) {
                if (item.getAmount() <= 1) inv.setItem(slot, null);
                else item.setAmount(item.getAmount() - 1);
                return true;
            }
        }
        return false;
    }

    // ------------------------- Killahead Bridge and Shadow Realm -------------------------

    private World getOrCreateShadowWorld() {
        World world = Bukkit.getWorld(SHADOW_WORLD_NAME);
        if (world == null) {
            WorldCreator creator = new WorldCreator(SHADOW_WORLD_NAME);
            creator.environment(World.Environment.NORMAL);
            creator.type(WorldType.NORMAL);
            world = creator.createWorld();
        }
        if (world == null) throw new IllegalStateException("Nie udało się utworzyć świata KrainaCieni.");
        world.setDifficulty(org.bukkit.Difficulty.HARD);
        world.setTime(18000L);
        world.setStorm(true);
        world.setThundering(true);
        world.setGameRule(org.bukkit.GameRule.DO_MOB_SPAWNING, true);
        return world;
    }

    private void buildKillaheadBridge(Player player) {
        World overworld = player.getWorld();
        World shadow = getOrCreateShadowWorld();
        Location overworldBase;
        if (overworld.equals(shadow)) {
            overworld = Bukkit.getWorlds().get(0);
            overworldBase = overworld.getSpawnLocation().clone().add(0, 1, 0);
        } else {
            overworldBase = player.getLocation().getBlock().getLocation().add(0, 1, 0);
        }
        Location shadowBase = shadow.getSpawnLocation().clone();
        shadowBase.setY(Math.max(shadow.getHighestBlockYAt(shadowBase) + 2, 100));
        buildGate(overworldBase);
        buildGate(shadowBase);
        Location overworldTarget = overworldBase.clone().add(0, 1, 4);
        Location shadowTarget = shadowBase.clone().add(0, 1, 4);
        for (int x = -1; x <= 1; x++) {
            for (int y = 1; y <= 3; y++) {
                Block a = overworldBase.clone().add(x, y, 0).getBlock();
                Block b = shadowBase.clone().add(x, y, 0).getBlock();
                a.setType(Material.NETHER_PORTAL, false);
                b.setType(Material.NETHER_PORTAL, false);
                addPortalLink(a.getLocation(), shadowTarget);
                addPortalLink(b.getLocation(), overworldTarget);
            }
        }
        shadow.setSpawnLocation(shadowTarget.getBlockX(), shadowTarget.getBlockY(), shadowTarget.getBlockZ());
        savePortalLinks();
        player.sendMessage(Component.text("Most Killahead został zbudowany. Fioletowa brama prowadzi do Krainy Cieni.", NamedTextColor.DARK_PURPLE));
        player.playSound(player.getLocation(), org.bukkit.Sound.BLOCK_END_PORTAL_SPAWN, 0.8f, 0.8f);
    }

    private void buildGate(Location base) {
        World world = base.getWorld();
        int bx = base.getBlockX(), by = base.getBlockY(), bz = base.getBlockZ();
        for (int z = -4; z <= 5; z++) {
            for (int x = -3; x <= 3; x++) {
                world.getBlockAt(bx + x, by - 1, bz + z).setType(Material.POLISHED_BLACKSTONE_BRICKS, false);
            }
        }
        for (int y = 0; y <= 4; y++) {
            for (int x : new int[]{-2, 2}) {
                world.getBlockAt(bx + x, by + y, bz).setType(Material.CHISELED_POLISHED_BLACKSTONE, false);
            }
        }
        for (int x = -2; x <= 2; x++) {
            world.getBlockAt(bx + x, by + 4, bz).setType(Material.POLISHED_BLACKSTONE_BRICKS, false);
        }
        for (int y = 0; y <= 3; y++) {
            world.getBlockAt(bx - 3, by + y, bz).setType(Material.DEEPSLATE_BRICKS, false);
            world.getBlockAt(bx + 3, by + y, bz).setType(Material.DEEPSLATE_BRICKS, false);
        }
        world.getBlockAt(bx - 2, by + 5, bz).setType(Material.SOUL_LANTERN, false);
        world.getBlockAt(bx + 2, by + 5, bz).setType(Material.SOUL_LANTERN, false);
        for (int x = -1; x <= 1; x++) {
            for (int y = 1; y <= 3; y++) {
                world.getBlockAt(bx + x, by + y, bz).setType(Material.AIR, false);
            }
        }
    }

    private void addPortalLink(Location from, Location target) {
        portalLinks.put(blockKey(from), locationString(target));
    }

    private String blockKey(Location location) {
        return location.getWorld().getName() + ";" + location.getBlockX() + ";" + location.getBlockY() + ";" + location.getBlockZ();
    }

    private String locationString(Location location) {
        return location.getWorld().getName() + ";" + location.getX() + ";" + location.getY() + ";" + location.getZ();
    }

    private Location parseLocation(String value) {
        try {
            String[] p = value.split(";");
            World world = Bukkit.getWorld(p[0]);
            if (world == null && p[0].equalsIgnoreCase(SHADOW_WORLD_NAME)) world = getOrCreateShadowWorld();
            if (world == null) return null;
            return new Location(world, Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]));
        } catch (Exception ignored) {
            return null;
        }
    }

    private void loadPortalLinks() {
        portalLinks.clear();
        for (String line : portalsConfig.getStringList("links")) {
            String[] p = line.split("\\|", 2);
            if (p.length == 2) portalLinks.put(p[0], p[1]);
        }
    }

    private void savePortalLinks() {
        if (portalsConfig == null) return;
        List<String> lines = new ArrayList<>();
        portalLinks.forEach((from, to) -> lines.add(from + "|" + to));
        portalsConfig.set("links", lines);
        try {
            portalsConfig.save(portalsFile);
        } catch (IOException ex) {
            getLogger().severe("Nie udało się zapisać portals.yml: " + ex.getMessage());
        }
    }

    @EventHandler
    public void onPortalMove(PlayerMoveEvent event) {
        if (event.getTo() == null || event.getFrom().getBlockX() == event.getTo().getBlockX()
                && event.getFrom().getBlockY() == event.getTo().getBlockY()
                && event.getFrom().getBlockZ() == event.getTo().getBlockZ()) return;
        Player player = event.getPlayer();
        long now = System.currentTimeMillis();
        if (portalCooldowns.getOrDefault(player.getUniqueId(), 0L) > now) return;
        Location feetBlock = event.getTo().getBlock().getLocation();
        String destinationString = portalLinks.get(blockKey(feetBlock));
        if (destinationString == null) destinationString = portalLinks.get(blockKey(feetBlock.clone().add(0, 1, 0)));
        if (destinationString == null) destinationString = portalLinks.get(blockKey(feetBlock.clone().add(0, -1, 0)));
        if (destinationString == null) return;
        Location destination = parseLocation(destinationString);
        if (destination == null) {
            player.sendMessage(Component.text("Drugi koniec mostu nie jest załadowany. Użyj /toa bridge ponownie.", NamedTextColor.RED));
            return;
        }
        destination.setYaw(player.getLocation().getYaw());
        destination.setPitch(player.getLocation().getPitch());
        portalCooldowns.put(player.getUniqueId(), now + 2500L);
        Bukkit.getScheduler().runTask(this, () -> player.teleport(destination));
        player.playSound(player.getLocation(), org.bukkit.Sound.BLOCK_PORTAL_TRAVEL, 0.8f, 1.0f);
    }

    // ------------------------- Gunmar and goblins -------------------------

    private void spawnNamedMob(Location location, String id) {
        String key = id.toLowerCase(Locale.ROOT);
        if (key.equals("gunmar")) {
            spawnGunmar(location);
            return;
        }
        if (key.equals("goblin") || key.equals("gobliny")) {
            spawnGoblin(location);
            return;
        }
        if (location.getWorld() != null) {
            // Unknown mob IDs must never remove nearby entities.
            getLogger().warning("Unknown mob id requested: " + id);
        }
    }

    private void spawnGunmar(Location location) {
        Ravager gunmar = (Ravager) location.getWorld().spawnEntity(location, EntityType.RAVAGER);
        gunmar.customName(Component.text("Gunmar", NamedTextColor.DARK_RED));
        gunmar.setCustomNameVisible(true);
        gunmar.setPersistent(true);
        gunmar.setRemoveWhenFarAway(false);
        gunmar.getPersistentDataContainer().set(mobTypeKey, PersistentDataType.STRING, "gunmar");
        var maxHealth = gunmar.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealth != null) maxHealth.setBaseValue(260.0);
        var speed = gunmar.getAttribute(Attribute.MOVEMENT_SPEED);
        if (speed != null) speed.setBaseValue(0.38);
        gunmar.setHealth(260.0);
        gunmar.setGlowing(true);
        gunmar.getWorld().spawnParticle(org.bukkit.Particle.SOUL, gunmar.getLocation().add(0, 1, 0), 30, 0.7, 0.8, 0.7, 0.03);
    }

    private void spawnGoblin(Location location) {
        Zombie goblin = (Zombie) location.getWorld().spawnEntity(location, EntityType.ZOMBIE);
        goblin.setBaby(true);
        goblin.customName(Component.text("Goblin", NamedTextColor.GREEN));
        goblin.setCustomNameVisible(true);
        goblin.setPersistent(true);
        goblin.setRemoveWhenFarAway(false);
        goblin.getPersistentDataContainer().set(mobTypeKey, PersistentDataType.STRING, "goblin");
        var maxHealth = goblin.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealth != null) maxHealth.setBaseValue(16.0);
        goblin.setHealth(16.0);
    }

    @EventHandler
    public void onNamedMobDeath(EntityDeathEvent event) {
        String type = event.getEntity().getPersistentDataContainer().get(mobTypeKey, PersistentDataType.STRING);
        if ("gunmar".equals(type)) {
            event.getDrops().clear();
            event.getDrops().add(createNamedItem("eye"));
            event.setDroppedExp(100);
            event.getEntity().getWorld().strikeLightningEffect(event.getEntity().getLocation());
            event.getDrops().add(createNamedItem("killahead"));
            for (Player online : Bukkit.getOnlinePlayers()) {
                online.sendMessage(Component.text("Gunmar został pokonany. Oko Gunmara i Kamień Killahead wypadły na ziemię!", NamedTextColor.GOLD));
            }
        } else if ("goblin".equals(type) && Math.random() < 0.12) {
            event.getDrops().add(createNamedItem("heartstone"));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        if (armorBackups.containsKey(event.getPlayer().getUniqueId())) restoreTransformation(event.getPlayer());
        portalCooldowns.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        if (armorBackups.containsKey(player.getUniqueId())) restoreAfterRespawn.add(player.getUniqueId());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        if (!restoreAfterRespawn.remove(event.getPlayer().getUniqueId())) return;
        Bukkit.getScheduler().runTask(this, () -> restoreTransformation(event.getPlayer()));
    }
}
