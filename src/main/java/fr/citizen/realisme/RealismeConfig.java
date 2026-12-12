package fr.citizen.realisme;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Réglages modifiables à chaud : config/citizenrealisme/realisme.json puis /realisme admin recharger.
 */
public final class RealismeConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static RealismeConfig current = new RealismeConfig();

    public Poids poids = new Poids();
    public Inventaire inventaire = new Inventaire();
    public Craft craft = new Craft();
    public Enchantement enchantement = new Enchantement();
    public Affichage equipementVisible = new Affichage();
    public SophisticatedBackpacks sophisticatedBackpacks = new SophisticatedBackpacks();

    /** Sacs du mod Sophisticated Backpacks (si présent). */
    public static final class SophisticatedBackpacks {
        /** Le contenu des sacs compte dans le poids (dans l'inventaire ou porté dans le dos). */
        public boolean compterContenu = true;
        public double poidsSacVide = 1.5;
        /** Capacité ajoutée quand un sac Sophisticated Backpacks est porté dans le dos (0 = aucune). */
        public double bonusCapaciteSiPorte = 0.0;
    }

    public static final class Poids {
        public boolean actif = true;
        public double capaciteBase = 60.0;
        public double bonusSacoche = 20.0;
        public double bonusSacADos = 45.0;
        /** Au-delà de 100 % : -0.8 % de vitesse par % de surcharge, plafonné à ralentissementMax. */
        public double ralentissementParSurcharge = 0.8;
        public double ralentissementMax = 0.6;
        /** Charge (en part de la capacité) à partir de laquelle on ne peut plus sprinter / sauter. */
        public double seuilSansSprint = 1.25;
        public double seuilSansSaut = 1.5;
        /**
         * Version des tables de poids ci-dessous. Version 2 : poids logiques (matière du bloc x part du bloc pour les
         * dalles, escaliers..., blocs de stockage = 9 fois leur contenu). Les anciennes valeurs par défaut sont remplacées
         * automatiquement, les valeurs ajoutées ou modifiées par l'admin sont gardées.
         */
        public int versionPoids;
        /** Poids d'un objet (kg) par identifiant : remplace le calcul automatique. */
        public Map<String, Double> objets = defaultObjets();
        /** Poids par tag d'objets (sans #), vérifiés dans l'ordre (pour un bloc, multiplié par sa forme). */
        public Map<String, Double> tags = defaultTags();

        static final int VERSION_POIDS = 2;

        static Map<String, Double> defaultObjets() {
            Map<String, Double> m = new LinkedHashMap<>();
            // métal travaillé (en kg ; 1 lingot de fer = 0,5)
            m.put("minecraft:anvil", 15.5);            // 3 blocs de fer + 4 lingots
            m.put("minecraft:chipped_anvil", 15.5);
            m.put("minecraft:damaged_anvil", 15.5);
            m.put("minecraft:cauldron", 3.5);          // 7 lingots
            m.put("minecraft:hopper", 4.9);            // 5 lingots + un coffre
            m.put("minecraft:iron_door", 1.0);
            m.put("minecraft:iron_trapdoor", 2.0);
            m.put("minecraft:iron_bars", 0.2);
            m.put("minecraft:chain", 0.6);
            m.put("minecraft:heavy_weighted_pressure_plate", 1.0);
            m.put("minecraft:light_weighted_pressure_plate", 1.8);
            m.put("minecraft:rail", 0.2);
            m.put("minecraft:powered_rail", 0.3);
            m.put("minecraft:detector_rail", 0.2);
            m.put("minecraft:activator_rail", 0.2);
            m.put("minecraft:gold_ingot", 0.9);        // l'or est près de 2 fois plus dense que le fer
            m.put("minecraft:gold_nugget", 0.1);
            m.put("minecraft:netherite_ingot", 1.0);
            m.put("minecraft:netherite_scrap", 0.4);
            m.put("minecraft:iron_nugget", 0.06);
            // seaux remplis : seau (1,5) + contenu
            m.put("minecraft:water_bucket", 4.5);
            m.put("minecraft:lava_bucket", 4.5);
            m.put("minecraft:milk_bucket", 4.5);
            m.put("minecraft:powder_snow_bucket", 2.0);
            m.put("minecraft:lantern", 0.5);
            m.put("minecraft:soul_lantern", 0.5);
            // glace (le son « verre » la ferait trop légère)
            m.put("minecraft:ice", 0.9);
            m.put("minecraft:packed_ice", 0.9);
            m.put("minecraft:blue_ice", 0.9);
            // pierres lourdes
            m.put("minecraft:obsidian", 3.0);
            m.put("minecraft:crying_obsidian", 3.0);
            // petits objets
            m.put("minecraft:stick", 0.15);            // 2 planches donnent 4 bâtons
            m.put("minecraft:torch", 0.06);
            m.put("minecraft:coal", 0.1);
            m.put("minecraft:charcoal", 0.1);
            m.put("minecraft:feather", 0.01);
            m.put("minecraft:paper", 0.01);
            m.put("minecraft:string", 0.01);
            return m;
        }

        static Map<String, Double> defaultTags() {
            Map<String, Double> m = new LinkedHashMap<>();
            m.put("c:ores", 2.0);              // pierre + minerai
            m.put("c:raw_materials", 0.6);     // bloc de minerai brut = 9 x 0,6
            m.put("c:ingots", 0.5);            // bloc de métal = 9 lingots
            m.put("c:nuggets", 0.06);          // 9 pépites = 1 lingot
            m.put("c:gems", 0.2);
            m.put("c:dusts", 0.1);
            m.put("minecraft:logs", 1.2);      // 1 bûche = 4 planches
            m.put("minecraft:planks", 0.3);
            m.put("minecraft:wool", 0.3);
            m.put("minecraft:leaves", 0.1);
            m.put("minecraft:saplings", 0.05);
            m.put("minecraft:flowers", 0.05);
            m.put("c:glass_blocks", 0.5);
            m.put("c:sands", 1.3);
            m.put("c:gravels", 1.4);
            m.put("minecraft:dirt", 1.2);
            m.put("c:obsidians", 3.0);
            m.put("c:stones", 1.5);
            m.put("c:cobblestones", 1.5);
            m.put("minecraft:terracotta", 1.5);
            m.put("c:chests", 2.4);            // 8 planches
            m.put("c:barrels", 2.1);           // 6 planches + 2 dalles
            return m;
        }

        /** Anciennes valeurs par défaut (version 1), pour savoir lesquelles l'admin avait changées. */
        static Map<String, Double> oldObjets() {
            return Map.of("minecraft:anvil", 25.0, "minecraft:obsidian", 3.0, "minecraft:water_bucket", 4.0,
                    "minecraft:lava_bucket", 4.0, "minecraft:feather", 0.01, "minecraft:paper", 0.01);
        }

        static Map<String, Double> oldTags() {
            Map<String, Double> m = new LinkedHashMap<>();
            m.put("c:storage_blocks", 6.0);
            m.put("c:ores", 2.5);
            m.put("c:raw_materials", 0.6);
            m.put("c:ingots", 0.5);
            m.put("c:nuggets", 0.05);
            m.put("c:gems", 0.1);
            m.put("c:dusts", 0.05);
            m.put("minecraft:logs", 1.2);
            m.put("minecraft:planks", 0.5);
            m.put("minecraft:wool", 0.3);
            m.put("minecraft:wool_carpets", 0.1);
            m.put("minecraft:leaves", 0.1);
            m.put("minecraft:saplings", 0.05);
            m.put("minecraft:flowers", 0.02);
            m.put("c:glass_blocks", 0.5);
            m.put("c:sands", 1.3);
            m.put("minecraft:dirt", 1.2);
            m.put("c:stones", 1.5);
            m.put("c:cobblestones", 1.5);
            m.put("c:chests", 3.0);
            m.put("c:barrels", 3.0);
            return m;
        }

        /** Remplace les anciennes valeurs par défaut par les nouvelles, garde ce que l'admin a ajouté ou modifié. */
        boolean migrate() {
            if (versionPoids >= VERSION_POIDS) return false;
            objets = merge(defaultObjets(), objets, oldObjets());
            tags = merge(defaultTags(), tags, oldTags());
            versionPoids = VERSION_POIDS;
            return true;
        }

        private static Map<String, Double> merge(Map<String, Double> fresh, Map<String, Double> current, Map<String, Double> old) {
            Map<String, Double> out = new LinkedHashMap<>(fresh);
            if (current != null) {
                for (Map.Entry<String, Double> e : current.entrySet()) {
                    Double before = old.get(e.getKey());
                    boolean custom = before == null || !before.equals(e.getValue());
                    if (custom && e.getValue() != null) out.put(e.getKey(), e.getValue());
                }
            }
            return out;
        }
    }

    public static final class Inventaire {
        public boolean actif = true;
        /** Rangées de l'inventaire principal (au-dessus de la barre rapide) ouvertes sans sac. */
        public int rangeesDeBase = 1;
        public int rangeesSacoche = 1;
        public int rangeesSacADos = 2;
        public boolean ignorerCreatif = true;
    }

    public static final class Craft {
        public boolean actif = true;
        /** Crafts avec au plus ce nombre de cases remplies et sans outil : instantanés et sans échec. */
        public int casesInstantanees = 2;
        public int ticksParCase = 8;
        public int ticksAvecOutil = 20;
        public int penaliteParCase = 2;
        public int penaliteParIngredient = 3;
        public int bonusOutilEnBonEtat = 5;
        public int reussiteMin = 70;
        public int reussiteMax = 99;
        /** Chance (en %) de perdre chaque ingrédient quand le craft rate. */
        public int pertePourcent = 50;
        public boolean annulerSiBouge = true;
        public double distanceMax = 0.6;
        /** Outil imposé pour un objet : "minecraft:shield": "marteau". */
        public Map<String, String> outilParObjet = new LinkedHashMap<>(Map.of("minecraft:shield", "marteau"));
        /** Objets qui ne demandent jamais d'outil. */
        public List<String> sansOutil = new ArrayList<>(List.of("minecraft:crafting_table"));
    }

    public static final class Enchantement {
        public boolean actif = true;
        /** Taux de réussite de base des 3 options de la table (en %). */
        public int[] reussiteBase = {92, 78, 62};
        public double bonusParBibliotheque = 1.0;
        public int reussiteMin = 5;
        public int reussiteMax = 98;
        /** Sur un échec : chance (en %) que l'objet reçoive une malédiction. */
        public int chanceMalediction = 35;
        public Map<String, Integer> catalyseursOption1 = new LinkedHashMap<>(Map.of("minecraft:amethyst_shard", 1));
        public Map<String, Integer> catalyseursOption2 = new LinkedHashMap<>(Map.of("minecraft:amethyst_shard", 2, "minecraft:glowstone_dust", 1));
        public Map<String, Integer> catalyseursOption3 = new LinkedHashMap<>(Map.of("minecraft:amethyst_shard", 3, "minecraft:ender_pearl", 1));

        public Map<String, Integer> catalysts(int option) {
            return switch (option) {
                case 0 -> catalyseursOption1;
                case 1 -> catalyseursOption2;
                default -> catalyseursOption3;
            };
        }
    }

    public static final class Affichage {
        public boolean actif = true;
        public boolean sac = true;
        public boolean armes = true;
        public boolean outils = true;
    }

    public static RealismeConfig get() {
        return current;
    }

    public static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("citizenrealisme").resolve("realisme.json");
    }

    /** Charge le fichier (le crée avec les valeurs par défaut s'il manque). Renvoie un message d'erreur ou null. */
    public static synchronized String load() {
        Path path = file();
        try {
            Files.createDirectories(path.getParent());
            if (Files.exists(path)) {
                try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                    RealismeConfig loaded = GSON.fromJson(reader, RealismeConfig.class);
                    if (loaded != null) {
                        loaded.fillMissing();
                        if (loaded.poids.versionPoids < Poids.VERSION_POIDS) {
                            // sauvegarde avant de mettre à jour les tables de poids
                            Files.copy(path, path.resolveSibling("realisme.avant-poids-v2.json"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                            loaded.poids.migrate();
                            CitizenRealisme.LOGGER.info("[Citizen Réalisme] Poids mis à jour (version {}) ; ancien fichier : realisme.avant-poids-v2.json", Poids.VERSION_POIDS);
                        }
                        current = loaded;
                    }
                }
            }
            if (current.poids.versionPoids < Poids.VERSION_POIDS) current.poids.migrate(); // nouveau fichier
            try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                GSON.toJson(current, writer);
            }
            Weights.clearCache();
            return null;
        } catch (IOException | RuntimeException e) {
            CitizenRealisme.LOGGER.error("[Citizen Réalisme] Réglages illisibles ({}), valeurs précédentes conservées", path, e);
            return e.getMessage();
        }
    }

    private void fillMissing() {
        if (poids == null) poids = new Poids();
        if (poids.objets == null) poids.objets = new LinkedHashMap<>();
        if (poids.tags == null) poids.tags = new LinkedHashMap<>();
        if (inventaire == null) inventaire = new Inventaire();
        if (craft == null) craft = new Craft();
        if (craft.outilParObjet == null) craft.outilParObjet = new LinkedHashMap<>();
        if (craft.sansOutil == null) craft.sansOutil = new ArrayList<>();
        if (enchantement == null) enchantement = new Enchantement();
        if (enchantement.reussiteBase == null || enchantement.reussiteBase.length < 3) enchantement.reussiteBase = new int[]{92, 78, 62};
        if (enchantement.catalyseursOption1 == null) enchantement.catalyseursOption1 = new LinkedHashMap<>();
        if (enchantement.catalyseursOption2 == null) enchantement.catalyseursOption2 = new LinkedHashMap<>();
        if (enchantement.catalyseursOption3 == null) enchantement.catalyseursOption3 = new LinkedHashMap<>();
        if (equipementVisible == null) equipementVisible = new Affichage();
        if (sophisticatedBackpacks == null) sophisticatedBackpacks = new SophisticatedBackpacks();
    }
}
