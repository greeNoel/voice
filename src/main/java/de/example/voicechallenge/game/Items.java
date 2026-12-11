package de.example.voicechallenge.game;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.loot.LootContext;
import org.bukkit.loot.LootTable;
import org.bukkit.loot.LootTables;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Items geben, nehmen und durcheinanderbringen. */
public final class Items {

    private static final Material[] MLG = {
            Material.WATER_BUCKET, Material.HAY_BLOCK, Material.OAK_BOAT, Material.SLIME_BLOCK,
            Material.COBWEB, Material.LADDER, Material.POWDER_SNOW_BUCKET};
    private static final Material[] TOOLS = {
            Material.WOODEN_PICKAXE, Material.WOODEN_AXE, Material.WOODEN_SHOVEL, Material.WOODEN_HOE,
            Material.STONE_PICKAXE, Material.STONE_AXE, Material.STONE_SHOVEL, Material.STONE_HOE,
            Material.IRON_PICKAXE, Material.IRON_AXE, Material.IRON_SHOVEL, Material.IRON_HOE,
            Material.GOLDEN_PICKAXE, Material.GOLDEN_AXE, Material.GOLDEN_SHOVEL, Material.GOLDEN_HOE,
            Material.DIAMOND_PICKAXE, Material.DIAMOND_AXE, Material.DIAMOND_SHOVEL, Material.DIAMOND_HOE,
            Material.SHEARS, Material.FLINT_AND_STEEL, Material.FISHING_ROD};
    private static final Material[] ARMOR = {
            Material.LEATHER_HELMET, Material.LEATHER_CHESTPLATE, Material.LEATHER_LEGGINGS, Material.LEATHER_BOOTS,
            Material.CHAINMAIL_HELMET, Material.CHAINMAIL_CHESTPLATE, Material.CHAINMAIL_LEGGINGS, Material.CHAINMAIL_BOOTS,
            Material.IRON_HELMET, Material.IRON_CHESTPLATE, Material.IRON_LEGGINGS, Material.IRON_BOOTS,
            Material.GOLDEN_HELMET, Material.GOLDEN_CHESTPLATE, Material.GOLDEN_LEGGINGS, Material.GOLDEN_BOOTS,
            Material.DIAMOND_HELMET, Material.DIAMOND_CHESTPLATE, Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS,
            Material.TURTLE_HELMET};
    private static final LootTables[] TREASURES = {
            LootTables.SIMPLE_DUNGEON, LootTables.DESERT_PYRAMID, LootTables.JUNGLE_TEMPLE,
            LootTables.ABANDONED_MINESHAFT, LootTables.BURIED_TREASURE, LootTables.SHIPWRECK_TREASURE,
            LootTables.PILLAGER_OUTPOST, LootTables.STRONGHOLD_CORRIDOR, LootTables.WOODLAND_MANSION,
            LootTables.ANCIENT_CITY, LootTables.BASTION_TREASURE, LootTables.RUINED_PORTAL,
            LootTables.END_CITY_TREASURE, LootTables.NETHER_BRIDGE, LootTables.IGLOO_CHEST,
            LootTables.UNDERWATER_RUIN_BIG, LootTables.TRIAL_CHAMBERS_REWARD};

    private final Random random;
    private List<Material> anyItems;
    private List<Material> foods;

    public Items(Random random) {
        this.random = random;
    }

    // ------------------------------------------------------------ geben

    /** Ins Inventar, was nicht passt, faellt vor die Fuesse. */
    public void give(Player p, ItemStack... items) {
        Map<Integer, ItemStack> left = p.getInventory().addItem(items);
        for (ItemStack rest : left.values()) {
            p.getWorld().dropItemNaturally(p.getLocation(), rest);
        }
    }

    public void give(Player p, Material m, int amount) {
        give(p, new ItemStack(m, amount));
    }

    public void giveRandomOf(Player p, Material[] pool) {
        give(p, pool[random.nextInt(pool.length)], 1);
    }

    public void randomTool(Player p) {
        giveRandomOf(p, TOOLS);
    }

    public void randomArmor(Player p) {
        giveRandomOf(p, ARMOR);
    }

    /** "Geschenk", "ja": irgendein normales Item. */
    public void randomItem(Player p) {
        World w = p.getWorld();
        if (anyItems == null) {
            anyItems = new ArrayList<>();
            for (Material m : Material.values()) {
                if (!m.isLegacy() && m.isItem() && !m.isAir() && w.isEnabled(m.asItemType()) && !technical(m)) {
                    anyItems.add(m);
                }
            }
        }
        give(p, anyItems.get(random.nextInt(anyItems.size())), 1);
    }

    /** "bitte": zufaelliges Essen (1-4 Stueck). */
    public void randomFood(Player p) {
        World w = p.getWorld();
        if (foods == null) {
            foods = new ArrayList<>();
            for (Material m : Material.values()) {
                if (!m.isLegacy() && m.isItem() && m.isEdible() && w.isEnabled(m.asItemType())) {
                    foods.add(m);
                }
            }
        }
        Material m = foods.get(random.nextInt(foods.size()));
        give(p, m, Math.min(m.getMaxStackSize(), 1 + random.nextInt(4)));
    }

    private static boolean technical(Material m) {
        String n = m.name();
        return n.contains("COMMAND_BLOCK") || n.startsWith("STRUCTURE_") || n.equals("JIGSAW") || n.equals("BARRIER")
                || n.equals("LIGHT") || n.equals("DEBUG_STICK") || n.equals("KNOWLEDGE_BOOK") || n.equals("BEDROCK")
                || n.endsWith("SPAWN_EGG") || n.contains("SPAWNER") || n.equals("VAULT") || n.equals("END_PORTAL_FRAME")
                || n.equals("REINFORCED_DEEPSLATE") || n.equals("PETRIFIED_OAK_SLAB") || n.startsWith("TEST_")
                || n.equals("FARMLAND") || n.equals("DIRT_PATH") || n.equals("FROGSPAWN") || n.startsWith("INFESTED_");
    }

    /** "Buch": zufaelliges verzaubertes Buch. */
    public void enchantedBook(Player p) {
        List<Enchantment> all = new ArrayList<>();
        RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT).forEach(all::add);
        if (all.isEmpty()) {
            return;
        }
        Enchantment e = all.get(random.nextInt(all.size()));
        ItemStack book = new ItemStack(Material.ENCHANTED_BOOK);
        EnchantmentStorageMeta meta = (EnchantmentStorageMeta) book.getItemMeta();
        meta.addStoredEnchant(e, 1 + random.nextInt(Math.max(1, e.getMaxLevel())), true);
        book.setItemMeta(meta);
        give(p, book);
    }

    /** "Schatz": Truhen-Loot aus einem zufaelligen Bauwerk. */
    public void treasure(Player p) {
        LootTable table = TREASURES[random.nextInt(TREASURES.length)].getLootTable();
        try {
            Collection<ItemStack> loot = table.populateLoot(random, new LootContext.Builder(p.getLocation()).lootedEntity(p).build());
            if (loot.isEmpty()) {
                randomItem(p);
                return;
            }
            give(p, loot.toArray(new ItemStack[0]));
        } catch (RuntimeException e) {
            randomItem(p);
        }
    }

    /** "farmen": Steinwerkzeuge, Lederruestung, Essen und Fackeln. */
    public void starterKit(Player p) {
        give(p,
                new ItemStack(Material.STONE_SWORD), new ItemStack(Material.STONE_PICKAXE),
                new ItemStack(Material.STONE_AXE), new ItemStack(Material.STONE_SHOVEL),
                new ItemStack(Material.LEATHER_HELMET), new ItemStack(Material.LEATHER_CHESTPLATE),
                new ItemStack(Material.LEATHER_LEGGINGS), new ItemStack(Material.LEATHER_BOOTS),
                new ItemStack(Material.BREAD, 16), new ItemStack(Material.TORCH, 16));
    }

    /** "Wasser": zufaelliges MLG-Item direkt in die Hand (bisheriges Item wandert ins Inventar). */
    public void mlgItemInHand(Player p) {
        PlayerInventory inv = p.getInventory();
        ItemStack old = inv.getItemInMainHand();
        inv.setItemInMainHand(new ItemStack(MLG[random.nextInt(MLG.length)]));
        if (!old.isEmpty()) {
            give(p, old);
        }
    }

    // ------------------------------------------------------------ nehmen

    /** "Müll", "Pech": ein zufaelliges Item aus dem Inventar loeschen. */
    public void deleteRandom(Player p) {
        PlayerInventory inv = p.getInventory();
        ItemStack[] contents = inv.getContents();
        List<Integer> filled = new ArrayList<>();
        for (int i = 0; i < contents.length; i++) {
            if (contents[i] != null && !contents[i].isEmpty()) {
                filled.add(i);
            }
        }
        if (!filled.isEmpty()) {
            inv.setItem(filled.get(random.nextInt(filled.size())), null);
        }
    }

    /** "verlieren": ganzes Inventar faellt auf den Boden. */
    public void dropAll(Player p) {
        PlayerInventory inv = p.getInventory();
        Location at = p.getLocation();
        for (ItemStack stack : inv.getContents()) {
            if (stack != null && !stack.isEmpty()) {
                Item item = p.getWorld().dropItemNaturally(at, stack.clone());
                item.setPickupDelay(40);
            }
        }
        inv.clear();
    }

    /** "Hand": Item in der Hand fallen lassen. */
    public void dropHand(Player p) {
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand.isEmpty()) {
            return;
        }
        p.getInventory().setItemInMainHand(null);
        Location eye = p.getEyeLocation();
        Item item = p.getWorld().dropItem(eye.clone().subtract(0, 0.3, 0), hand);
        item.setVelocity(eye.getDirection().multiply(0.35));
        item.setPickupDelay(40);
    }

    /** "Tasche": Hotbar durchmischen. */
    public void shuffleHotbar(Player p) {
        PlayerInventory inv = p.getInventory();
        List<ItemStack> bar = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            bar.add(inv.getItem(i));
        }
        Collections.shuffle(bar, random);
        for (int i = 0; i < 9; i++) {
            inv.setItem(i, bar.get(i));
        }
    }
}
