package fr.citizen.realisme;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Poids (kg) des objets et charge totale d'un joueur. */
public final class Weights {
    private static final Map<Item, Double> CACHE = new ConcurrentHashMap<>();
    private static volatile List<Map.Entry<TagKey<Item>, Double>> tagRules;

    private Weights() {
    }

    public static void clearCache() {
        CACHE.clear();
        tagRules = null;
    }

    /** Poids d'un seul exemplaire de l'objet, contenu compris (boîtes de Shulker...). */
    public static double unit(ItemStack stack) {
        return unit(stack, 0);
    }

    private static double unit(ItemStack stack, int depth) {
        if (stack.isEmpty() || RealismeItems.isLock(stack)) return 0;
        if (BackpackCompat.isSophisticated(stack)) {
            RealismeConfig.SophisticatedBackpacks cfg = RealismeConfig.get().sophisticatedBackpacks;
            double w = cfg.poidsSacVide;
            if (cfg.compterContenu && depth < 3) {
                for (ItemStack inner : BackpackCompat.contents(stack)) w += unit(inner, depth + 1) * inner.getCount();
            }
            return w;
        }
        String bag = RealismeItems.bagId(stack);
        if (bag != null) return RealismeItems.SAC_A_DOS.equals(bag) ? 1.5 : 0.8;
        String tool = RealismeItems.toolId(stack);
        if (tool != null) return RealismeItems.MARTEAU.equals(tool) ? 1.2 : 0.3;
        double w = weightOf(stack.getItem(), 0);
        ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
        if (contents != null) {
            for (ItemStack inner : contents.nonEmptyItems()) {
                w += unit(inner, depth + 1) * inner.getCount();
            }
        }
        return w;
    }

    public static double of(ItemStack stack) {
        return unit(stack) * stack.getCount();
    }

    /** Charge totale portée : inventaire, armure, main secondaire et objet tenu au curseur. */
    public static double carried(Player player) {
        Inventory inv = player.getInventory();
        java.util.Set<java.util.UUID> backpacks = new java.util.HashSet<>();
        double total = 0;
        for (ItemStack s : inv.items) total += counted(s, backpacks);
        for (ItemStack s : inv.armor) total += counted(s, backpacks);
        for (ItemStack s : inv.offhand) total += counted(s, backpacks);
        total += counted(player.containerMenu.getCarried(), backpacks);
        for (ItemStack s : BackpackCompat.worn(player)) total += counted(s, backpacks);
        return total;
    }

    /** Un même sac Sophisticated Backpacks (même stockage) n'est compté qu'une fois. */
    private static double counted(ItemStack stack, java.util.Set<java.util.UUID> backpacks) {
        java.util.UUID id = BackpackCompat.storageId(stack);
        if (id != null && !backpacks.add(id)) return 0;
        return of(stack);
    }

    public static double capacity(Player player) {
        RealismeConfig.Poids cfg = RealismeConfig.get().poids;
        String bag = Bags.equipped(player);
        double cap = cfg.capaciteBase;
        if (RealismeItems.SACOCHE.equals(bag)) cap += cfg.bonusSacoche;
        if (RealismeItems.SAC_A_DOS.equals(bag)) cap += cfg.bonusSacADos;
        double sb = RealismeConfig.get().sophisticatedBackpacks.bonusCapaciteSiPorte;
        if (sb > 0) {
            for (ItemStack s : BackpackCompat.worn(player)) {
                if (BackpackCompat.isSophisticated(s)) {
                    cap += sb;
                    break;
                }
            }
        }
        return cap;
    }

    private static List<Map.Entry<TagKey<Item>, Double>> tagRules() {
        List<Map.Entry<TagKey<Item>, Double>> rules = tagRules;
        if (rules == null) {
            rules = new ArrayList<>();
            for (Map.Entry<String, Double> e : RealismeConfig.get().poids.tags.entrySet()) {
                ResourceLocation id = ResourceLocation.tryParse(e.getKey().startsWith("#") ? e.getKey().substring(1) : e.getKey());
                if (id != null && e.getValue() != null) rules.add(Map.entry(TagKey.create(Registries.ITEM, id), e.getValue()));
            }
            tagRules = rules;
        }
        return rules;
    }

    /** Poids d'un objet (mis en cache). Pas de computeIfAbsent : le calcul d'un bloc peut demander celui d'un autre. */
    private static double weightOf(Item item, int depth) {
        Double cached = CACHE.get(item);
        if (cached != null) return cached;
        double w = compute(item, depth);
        CACHE.put(item, w);
        return w;
    }

    /** Poids affiché pour un objet, utilisé par l'autotest et /realisme admin. */
    public static double of(Item item) {
        return weightOf(item, 0);
    }

    /*
     * Logique des poids :
     *  - un bloc pèse selon sa MATIÈRE (pierre, bois, terre, verre, laine, métal...) ;
     *  - une forme pèse une PART du bloc d'origine : dalle = 1/2, escalier = 3/4, muret, barrière, porte, trappe,
     *    plaque, bouton, tapis, vitre, panneau...
     *  - un bloc de stockage pèse 9 fois son contenu (bloc de fer = 9 lingots, bloc de minerai brut = 9 minerais...) ;
     *  - les cas particuliers restent réglables dans realisme.json (« objets » puis « tags »).
     */
    private static double compute(Item item, int depth) {
        RealismeConfig.Poids cfg = RealismeConfig.get().poids;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        Double fixed = cfg.objets.get(id.toString());
        if (fixed != null) return fixed;

        if (item instanceof ArmorItem armor) {
            String material = armor.getMaterial().unwrapKey().map(k -> k.location().getPath()).orElse("iron");
            double chest = switch (material) {
                case "leather" -> 0.8;
                case "chainmail" -> 2.5;
                case "gold" -> 4.0;
                case "diamond" -> 3.0;
                case "netherite" -> 4.5;
                case "turtle", "armadillo" -> 1.5;
                default -> 3.5;
            };
            double factor = switch (armor.getType()) {
                case HELMET -> 0.5;
                case CHESTPLATE -> 1.0;
                case LEGGINGS -> 0.8;
                case BOOTS -> 0.4;
                default -> 1.0;
            };
            return round(chest * factor);
        }
        if (item instanceof TieredItem tiered) {
            Tier tier = tiered.getTier();
            if (tier == Tiers.WOOD) return 0.6;
            if (tier == Tiers.STONE) return 1.2;
            if (tier == Tiers.GOLD) return 1.6;
            if (tier == Tiers.DIAMOND) return 1.4;
            if (tier == Tiers.NETHERITE) return 2.0;
            return 1.5;
        }
        if (item instanceof MaceItem) return 5.0;
        if (item instanceof TridentItem) return 2.0;
        if (item instanceof ShieldItem) return 3.0;
        if (item instanceof CrossbowItem) return 1.5;
        if (item instanceof BowItem) return 0.8;
        if (item instanceof ElytraItem) return 1.5;
        if (item instanceof BucketItem) return 1.5;
        if (item instanceof MinecartItem) return 2.5;
        if (item instanceof BoatItem) return 1.5;

        ItemStack probe = new ItemStack(item);
        if (item instanceof BlockItem bi) {
            Block block = bi.getBlock();
            double shape = shapeFactor(block);
            // forme (dalle, escalier...) : une part du bloc d'origine
            if (shape < 1.0 && depth < 4) {
                Item base = baseOf(id);
                if (base != null) {
                    double f = shape;
                    if ((block instanceof DoorBlock || block instanceof TrapDoorBlock || block instanceof IronBarsBlock
                            || block instanceof BasePressurePlateBlock) && new ItemStack(base).is(STORAGE_BLOCKS)) f *= 0.25; // portes, trappes, barreaux en métal : faits de lingots, pas de blocs
                    return round(weightOf(base, depth + 1) * f);
                }
            }
            // bloc de stockage : 9 fois son contenu
            if (shape >= 1.0 && depth < 4 && probe.is(STORAGE_BLOCKS)) {
                Map.Entry<Item, Integer> unit = storageUnit(id);
                if (unit != null) return round(weightOf(unit.getKey(), depth + 1) * unit.getValue());
            }
            for (Map.Entry<TagKey<Item>, Double> rule : tagRules()) {
                if (probe.is(rule.getKey())) return round(rule.getValue() * shape);
            }
            return round(material(block) * shape);
        }

        for (Map.Entry<TagKey<Item>, Double> rule : tagRules()) {
            if (probe.is(rule.getKey())) return rule.getValue();
        }
        if (probe.has(DataComponents.FOOD)) return 0.15;
        return 0.1;
    }

    private static final TagKey<Item> STORAGE_BLOCKS = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "storage_blocks"));

    /** Part d'un bloc plein que représente la forme. */
    private static double shapeFactor(Block b) {
        if (b instanceof SlabBlock) return 0.5;
        if (b instanceof StairBlock) return 0.75;
        if (b instanceof WallBlock) return 0.6;
        if (b instanceof FenceGateBlock) return 0.4;
        if (b instanceof FenceBlock) return 0.35;
        if (b instanceof DoorBlock) return 0.6;
        if (b instanceof TrapDoorBlock) return 0.35;
        if (b instanceof BasePressurePlateBlock) return 0.1;
        if (b instanceof ButtonBlock) return 0.03;
        if (b instanceof CarpetBlock) return 0.1;
        if (b instanceof IronBarsBlock) return 0.2; // vitres et barreaux
        if (b instanceof SignBlock) return 0.3;
        if (b instanceof LadderBlock) return 0.15;
        if (b instanceof TorchBlock) return 0.05;
        if (b instanceof BaseRailBlock) return 0.2;
        if (b instanceof LanternBlock) return 0.3;
        return 1.0;
    }

    private static final String[] SHAPE_SUFFIXES = {"_hanging_sign", "_wall_sign", "_fence_gate", "_pressure_plate", "_trapdoor",
            "_stairs", "_button", "_carpet", "_fence", "_slab", "_wall", "_door", "_pane", "_sign"};

    /** Bloc plein d'origine d'une forme : chene_dalle -> planches de chêne, briques de pierre... */
    private static Item baseOf(ResourceLocation id) {
        String path = id.getPath();
        for (String suffix : SHAPE_SUFFIXES) {
            if (!path.endsWith(suffix)) continue;
            String base = path.substring(0, path.length() - suffix.length());
            if (base.isEmpty()) return null;
            for (String candidate : new String[]{base + "_planks", base + "s", base, base + "_block", base + "_wool"}) {
                Item it = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(id.getNamespace(), candidate));
                if (it instanceof BlockItem bi && it != Items.AIR && shapeFactor(bi.getBlock()) >= 1.0
                        && !BuiltInRegistries.ITEM.getKey(it).equals(id)) return it;
            }
            return null;
        }
        return null;
    }

    private static final Map<String, Map.Entry<String, Integer>> STORAGE_SPECIAL = Map.ofEntries(
            Map.entry("minecraft:lapis_block", Map.entry("minecraft:lapis_lazuli", 9)),
            Map.entry("minecraft:redstone_block", Map.entry("minecraft:redstone", 9)),
            Map.entry("minecraft:slime_block", Map.entry("minecraft:slime_ball", 9)),
            Map.entry("minecraft:hay_block", Map.entry("minecraft:wheat", 9)),
            Map.entry("minecraft:bone_block", Map.entry("minecraft:bone_meal", 9)),
            Map.entry("minecraft:dried_kelp_block", Map.entry("minecraft:dried_kelp", 9)),
            Map.entry("minecraft:amethyst_block", Map.entry("minecraft:amethyst_shard", 4)),
            Map.entry("minecraft:quartz_block", Map.entry("minecraft:quartz", 4)));

    /** Contenu d'un bloc de stockage : bloc de fer -> 9 lingots, bloc de fer brut -> 9 fer brut... */
    private static Map.Entry<Item, Integer> storageUnit(ResourceLocation id) {
        Map.Entry<String, Integer> special = STORAGE_SPECIAL.get(id.toString());
        if (special != null) {
            Item it = BuiltInRegistries.ITEM.get(ResourceLocation.parse(special.getKey()));
            return it == Items.AIR ? null : Map.entry(it, special.getValue());
        }
        String path = id.getPath();
        if (!path.endsWith("_block")) return null;
        String base = path.substring(0, path.length() - "_block".length());
        for (String candidate : new String[]{base + "_ingot", base, base + "_gem"}) {
            Item it = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(id.getNamespace(), candidate));
            if (it != Items.AIR && !(it instanceof BlockItem)) return Map.entry(it, 9);
        }
        return null;
    }

    private static final Set<SoundType> DEEPSLATE = soundSet(SoundType.DEEPSLATE, SoundType.DEEPSLATE_BRICKS, SoundType.DEEPSLATE_TILES,
            SoundType.POLISHED_DEEPSLATE);
    private static final Set<SoundType> STONE = soundSet(SoundType.STONE, SoundType.TUFF, SoundType.CALCITE, SoundType.DRIPSTONE_BLOCK,
            SoundType.BASALT, SoundType.NETHER_BRICKS, SoundType.NETHER_ORE, SoundType.NETHER_GOLD_ORE, SoundType.GILDED_BLACKSTONE,
            SoundType.MUD_BRICKS, SoundType.BONE_BLOCK, SoundType.CORAL_BLOCK, SoundType.LODESTONE, SoundType.ANCIENT_DEBRIS);
    private static final Set<SoundType> METAL = soundSet(SoundType.METAL, SoundType.COPPER, SoundType.ANVIL, SoundType.NETHERITE_BLOCK,
            SoundType.CHAIN, SoundType.LANTERN);
    private static final Set<SoundType> WOOD = soundSet(SoundType.WOOD, SoundType.NETHER_WOOD, SoundType.CHERRY_WOOD,
            SoundType.BAMBOO_WOOD, SoundType.STEM, SoundType.LADDER, SoundType.SCAFFOLDING, SoundType.CHISELED_BOOKSHELF);
    private static final Set<SoundType> LOOSE = soundSet(SoundType.SAND, SoundType.GRAVEL, SoundType.SOUL_SAND, SoundType.SOUL_SOIL,
            SoundType.ROOTED_DIRT, SoundType.MUD, SoundType.MUDDY_MANGROVE_ROOTS, SoundType.PACKED_MUD);

    private static Set<SoundType> soundSet(SoundType... sounds) {
        return new java.util.HashSet<>(java.util.Arrays.asList(sounds)); // tolère deux constantes identiques
    }

    /** Poids d'un bloc plein selon sa matière (reconnue au son du bloc, valable aussi pour les blocs des autres mods). */
    private static double material(Block block) {
        SoundType sound;
        try {
            sound = block.defaultBlockState().getSoundType();
        } catch (RuntimeException e) {
            return 1.0;
        }
        if (sound == SoundType.NETHERRACK) return 1.0;
        if (DEEPSLATE.contains(sound)) return 1.7;
        if (STONE.contains(sound)) return 1.5;
        if (METAL.contains(sound)) return 4.5;
        if (LOOSE.contains(sound)) return 1.3;
        if (WOOD.contains(sound)) return 1.0;
        if (sound == SoundType.GLASS) return 0.5;
        if (sound == SoundType.WOOL) return 0.3;
        if (sound == SoundType.SNOW) return 0.4;
        if (sound == SoundType.AMETHYST) return 1.0;
        boolean full;
        try {
            full = block.defaultBlockState().isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        } catch (RuntimeException e) {
            full = true;
        }
        return full ? 1.0 : 0.1; // plantes, fleurs, petits objets posables
    }

    private static double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    public static String format(double kg) {
        if (kg < 10) return String.format(java.util.Locale.FRANCE, "%.1f", kg);
        return String.valueOf(Math.round(kg));
    }
}
