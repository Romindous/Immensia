package ru.immensia.boot;

import java.util.*;
import java.util.stream.Collectors;
import io.papermc.paper.datacomponent.DataComponentType;
import io.papermc.paper.plugin.bootstrap.BootstrapContext;
import io.papermc.paper.plugin.bootstrap.PluginBootstrap;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.TypedKey;
import io.papermc.paper.registry.data.EnchantmentRegistryEntry;
import io.papermc.paper.registry.event.RegistryEvents;
import io.papermc.paper.registry.set.RegistryKeySet;
import io.papermc.paper.registry.set.RegistrySet;
import io.papermc.paper.registry.tag.Tag;
import io.papermc.paper.registry.tag.TagKey;
import net.kyori.adventure.key.Key;
import org.bukkit.Keyed;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Biome;
import org.bukkit.block.BlockType;
import org.bukkit.damage.DamageType;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemType;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;
import ru.immensia.Main;


public class IStrap implements PluginBootstrap {

    public static final String space = "immensia";

    private static final String LUNGE = "lunge", LOOTING = "looting", KNOCKBACK = "knockback", FIRE_ASPECT = "fire_aspect", IMPALING = "impaling", BREACH = "breach";

    public static NamespacedKey key(final String key) {
        final int ix = key.indexOf(':');
        return ix == -1 ? new NamespacedKey(space, key.toLowerCase(Locale.ROOT))
            : new NamespacedKey(key.substring(0, ix).toLowerCase(Locale.ROOT),
            key.substring(ix + 1).toLowerCase(Locale.ROOT));
    }

    public static NamespacedKey key(final Key key) {
        return new NamespacedKey(key.namespace(), key.value());
    }

    @Override
    public void bootstrap(final BootstrapContext cntx) {
        cntx.getLifecycleManager().registerEventHandler(RegistryEvents
            .entryAdd(RegistryKey.ENCHANTMENT).newHandler(event -> {// Increase the max level to 2x
                final EnchantmentRegistryEntry.Builder bld = event.builder();
                switch (event.key().key().asMinimalString()) {
                    case KNOCKBACK -> bld.supportedItems(RegistrySet.keySetFromValues(RegistryKey.ITEM, Set
                        .of(ItemType.COPPER_SWORD, ItemType.DIAMOND_SWORD, ItemType.IRON_SWORD, ItemType.STONE_SWORD,
                            ItemType.NETHERITE_SWORD, ItemType.WOODEN_SWORD, ItemType.GOLDEN_SWORD)));
                    case LUNGE -> bld.supportedItems(RegistrySet.keySetFromValues(RegistryKey.ITEM, Set
                        .of(ItemType.COPPER_SPEAR, ItemType.DIAMOND_SPEAR, ItemType.IRON_SPEAR, ItemType.STONE_SPEAR,
                            ItemType.GOLDEN_SPEAR, ItemType.NETHERITE_SPEAR, ItemType.TRIDENT, ItemType.WOODEN_SPEAR)));
                    case LOOTING -> bld.supportedItems(RegistrySet.keySetFromValues(RegistryKey.ITEM, Set
                        .of(ItemType.COPPER_SWORD, ItemType.DIAMOND_SWORD, ItemType.IRON_SWORD, ItemType.STONE_SWORD, ItemType.WOODEN_SWORD,
                            ItemType.NETHERITE_SWORD, ItemType.COPPER_SPEAR, ItemType.DIAMOND_SPEAR, ItemType.IRON_SPEAR, ItemType.STONE_SPEAR,
                            ItemType.WOODEN_SPEAR, ItemType.GOLDEN_SPEAR, ItemType.NETHERITE_SPEAR, ItemType.TRIDENT, ItemType.COPPER_AXE,
                            ItemType.DIAMOND_AXE, ItemType.IRON_AXE, ItemType.STONE_AXE, ItemType.WOODEN_AXE, ItemType.GOLDEN_AXE,
                            ItemType.NETHERITE_AXE, ItemType.GOLDEN_SWORD)));
                    case FIRE_ASPECT -> bld.supportedItems(RegistrySet.keySetFromValues(RegistryKey.ITEM, Set
                        .of(ItemType.COPPER_SWORD, ItemType.DIAMOND_SWORD, ItemType.IRON_SWORD, ItemType.STONE_SWORD, ItemType.WOODEN_SWORD,
                            ItemType.GOLDEN_SWORD, ItemType.NETHERITE_SWORD, ItemType.COPPER_SPEAR, ItemType.DIAMOND_SPEAR, ItemType.IRON_SPEAR,
                            ItemType.STONE_SPEAR, ItemType.WOODEN_SPEAR, ItemType.GOLDEN_SPEAR, ItemType.NETHERITE_SPEAR, ItemType.COPPER_AXE,
                            ItemType.DIAMOND_AXE, ItemType.IRON_AXE, ItemType.STONE_AXE, ItemType.WOODEN_AXE, ItemType.GOLDEN_AXE, ItemType.NETHERITE_AXE)));
                    case IMPALING -> bld.supportedItems(RegistrySet.keySetFromValues(RegistryKey.ITEM, Set
                        .of(ItemType.COPPER_SPEAR, ItemType.DIAMOND_SPEAR, ItemType.IRON_SPEAR, ItemType.STONE_SPEAR,
                            ItemType.WOODEN_SPEAR, ItemType.GOLDEN_SPEAR, ItemType.NETHERITE_SPEAR, ItemType.TRIDENT)));
                    case BREACH -> bld.supportedItems(RegistrySet.keySetFromValues(RegistryKey.ITEM, Set
                        .of(ItemType.MACE, ItemType.COPPER_AXE, ItemType.DIAMOND_AXE, ItemType.IRON_AXE,
                            ItemType.STONE_AXE, ItemType.WOODEN_AXE, ItemType.GOLDEN_AXE, ItemType.NETHERITE_AXE)));
                }
                bld.maxLevel(bld.maxLevel() == 1 ? 1 : bld.maxLevel() << 1);
            })
        );
    }

    public static <T extends Keyed> RegistryKeySet<T> regSetOf(final RegistryKey<T> reg, final String... keys) {
        return RegistrySet.keySet(reg, Arrays.stream(keys).map(k -> TypedKey.create(reg, Key.key(k))).toList());
    }

    public static <T extends Keyed> RegistryKeySet<T> regSetOf(final RegistryKey<T> reg, final Key... keys) {
        return RegistrySet.keySet(reg, Arrays.stream(keys).map(k -> TypedKey.create(reg, k)).toList());
    }

    public static <E extends Keyed> E get(final Key key, final E or) {
        final Registry<E> reg = regOf(or);
        final E val = reg == null ? null : reg.get(key);
        return val == null ? or : val;
    }

    @Nullable
    @SuppressWarnings("unchecked")
    public static <E extends @NotNull Keyed> Registry<E> regOf(final E val) {
        final Registry<?> reg = switch (val) {
            case final Sound ignored -> Main.registries.SOUNDS;
            case final Enchantment ignored -> Main.registries.ENCHANTS;
            case final ItemType ignored -> Main.registries.ITEMS;
            case final BlockType ignored -> Main.registries.BLOCKS;
            case final TrimMaterial ignored -> Main.registries.TRIM_TYPES;
            case final TrimPattern ignored -> Main.registries.TRIM_PATTS;
            case final EntityType ignored -> Main.registries.ENTITIES;
            case final Attribute ignored -> Main.registries.ATTRIBS;
            case final Biome ignored -> Main.registries.BIOMES;
            case final DamageType ignored -> Main.registries.DAMAGES;
            case final DataComponentType ignored -> Main.registries.COMPS;
            default -> {
                Main.log_warn("Registry of " + val.getClass().getSimpleName() + " is not defined");
                yield null;
            }
        };
        return reg == null ? null : (Registry<E>) reg;
    }

    @Nullable
    @SuppressWarnings("unchecked")
    public static <E extends @NotNull Keyed> RegistryKey<E> regKeyOf(final E val) {
        final RegistryKey<?> reg = switch (val) {
            case final Sound ignored -> RegistryKey.SOUND_EVENT;
            case final Enchantment ignored -> RegistryKey.ENCHANTMENT;
            case final ItemType ignored -> RegistryKey.ITEM;
            case final BlockType ignored -> RegistryKey.BLOCK;
            case final TrimMaterial ignored -> RegistryKey.TRIM_MATERIAL;
            case final TrimPattern ignored -> RegistryKey.TRIM_PATTERN;
            case final EntityType ignored -> RegistryKey.ENTITY_TYPE;
            case final Attribute ignored -> RegistryKey.ATTRIBUTE;
            case final Biome ignored -> RegistryKey.BIOME;
            case final DamageType ignored -> RegistryKey.DAMAGE_TYPE;
            case final DataComponentType ignored -> RegistryKey.DATA_COMPONENT_TYPE;
            default -> {
                Main.log_warn("Registry of " + val.getClass().getSimpleName() + " is not defined");
                yield null;
            }
        };
        return reg == null ? null : (RegistryKey<E>) reg;
    }

    public static <E extends Keyed> NamespacedKey keyOf(final E val) {
        final Registry<E> reg = regOf(val);
        final NamespacedKey nk = reg == null ? null : reg.getKey(val);
        return nk == null ? key(val.key()) : nk;
    }

    public static <E extends Keyed> List<E> getAll(final RegistryKey<E> reg) {
        final Registry<E> rg = RegistryAccess.registryAccess().getRegistry(reg);
        return rg.stream().collect(Collectors.toList());
    }

    private static final Map<RegistryKey<? extends Keyed>, List<Tag<? extends @NotNull Keyed>>> tags = new HashMap<>();
    @Deprecated
    public static <T extends Keyed> Tag<T> regTag(final TagKey<T> key, final Collection<T> def) {
        final Registry<T> reg = RegistryAccess.registryAccess().getRegistry(key.registryKey());
        if (reg.hasTag(key)) return reg.getTag(key);
        final Tag<T> tag = new Tag<T>() {
            private final Set<TypedKey<T>> keys = def.stream()
                .map(i -> TypedKey.create(key.registryKey(), i.key()))
                .collect(Collectors.toUnmodifiableSet());

            public @NonNull TagKey<T> tagKey() {return key;}
            public @NonNull RegistryKey<T> registryKey() {return key.registryKey();}
            public boolean contains(final @NonNull TypedKey<T> tk) {return keys.contains(tk);}
            public @NonNull @Unmodifiable Collection<TypedKey<T>> values() {return keys;}
            public @NonNull @Unmodifiable Collection<T> resolve() {
                return keys.stream().map(t -> reg.get(t)).toList();
            }
        };
        tags.computeIfAbsent(tag.registryKey(), t -> new ArrayList<>()).add(tag);
        return tag;
    }

    public static <T extends Keyed> boolean hasTag(final TagKey<T> tk, final T val) {
        final Registry<T> reg = regOf(val);
        final TypedKey<T> tp = TypedKey.create(tk.registryKey(), val.key());
        if (!tags.isEmpty()) {
            for (final Tag<?> tg : tags.get(tk.registryKey())) {
                if (has(tg, tp)) return true;
            }
        }
        if (reg == null) return false;
        return reg.getTag(tk).contains(tp);
    }

    @SuppressWarnings("unchecked")
    private static <T extends Keyed> boolean has(final Tag<T> tag, final TypedKey<?> val) {
        return tag.contains((TypedKey<T>) val);
    }

    @SuppressWarnings("unchecked")
    public static <T extends Keyed> Set<T> getAll(final TagKey<T> tk) {
        final RegistryKey<T> rk = tk.registryKey();
        final Registry<T> reg = RegistryAccess.registryAccess().getRegistry(rk);
        if (!tags.isEmpty()) {
            final List<Tag<?>> tags = IStrap.tags.get(tk.registryKey());
            if (tags != null) {
                for (final Tag<?> tg : tags) if (tk.equals(tg.tagKey()))
                    return new HashSet<>(((Tag<T>) tg).resolve());
            }
        }
        return new HashSet<>(reg.getTag(tk).resolve());
    }
}
