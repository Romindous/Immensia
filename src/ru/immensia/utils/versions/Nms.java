package ru.immensia.utils.versions;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.DeathProtection;
import io.papermc.paper.math.BlockPosition;
import io.papermc.paper.persistence.PaperPersistentDataContainerView;
import io.papermc.paper.persistence.PersistentDataContainerView;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.bukkit.*;
import org.bukkit.block.BlockType;
import org.bukkit.block.data.BlockData;
import org.bukkit.craftbukkit.entity.CraftEntityTypes;
import org.bukkit.craftbukkit.entity.CraftLivingEntity;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.craftbukkit.persistence.CraftPersistentDataContainer;
import org.bukkit.craftbukkit.persistence.CraftPersistentDataTypeRegistry;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataContainer;
import ru.immensia.items.ItemBuilder;
import ru.immensia.utils.ClassUtil;
import ru.immensia.utils.NumUtil;
import ru.immensia.utils.locs.BVec;
import ru.immensia.utils.strings.StringUtil;


public class Nms {

    private static final Field CD_FIELD = getCDField();
    private static Field getCDField() {
        try {
            final Field cd = net.minecraft.world.entity.LivingEntity
                .class.getDeclaredField("attackStrengthTicker");
            cd.setAccessible(true);
            return cd;
        } catch (NoSuchFieldException e) {
            return null;
        }
    }

    private static final Field SWING_FIELD = getSwingField();
    private static Field getSwingField() {
        try {
            final Field cd = net.minecraft.world.entity.LivingEntity
                .class.getDeclaredField("swingState");
            cd.setAccessible(true);
            return cd;
        } catch (NoSuchFieldException e) {
            return null;
        }
    }

    public static void fakeItem(final Player p, final ItemStack it, final int slot) {
        sendPacket(p, new ClientboundSetPlayerInventoryPacket(slot, CraftItemStack.asNMSCopy(it)));
    }

    private static final int OFH_SLOT = 40;
    public static void totemPop(final Player p, final ItemStack totem) {
        fakeItem(p, new ItemBuilder(totem).set(DataComponentTypes.DEATH_PROTECTION,
            DeathProtection.deathProtection().build()).build(), OFH_SLOT);
        sendPacket(p, new ClientboundEntityEventPacket(Craft.toNMS(p), EntityEffect.PROTECTED_FROM_DEATH.getData()));
        fakeItem(p, p.getInventory().getItemInOffHand(), OFH_SLOT);
    }

    public static void totemWorldPop(final Player p, final ItemStack totem) {
        final PlayerInventory inv = p.getInventory();
        final ItemStack ofh = inv.getItemInOffHand();
        inv.setItemInOffHand(new ItemBuilder(totem).set(DataComponentTypes.DEATH_PROTECTION,
            DeathProtection.deathProtection().build()).build());
        p.playEffect(EntityEffect.PROTECTED_FROM_DEATH);
        inv.setItemInOffHand(ofh);
    }




    public static final CraftPersistentDataTypeRegistry PDT_REG = new CraftPersistentDataTypeRegistry();
    public static PersistentDataContainer newPDC() {return new CraftPersistentDataContainer(PDT_REG);}
    public static PersistentDataContainer newPDC(final PersistentDataContainerView data) {
        if (!(data instanceof final PaperPersistentDataContainerView pd))
            return new CraftPersistentDataContainer(PDT_REG);
        final Map<String, Tag> tags = new HashMap<>();
        for (final NamespacedKey nk : pd.getKeys()) {
            final String k = nk.asString(); tags.put(k, pd.getTag(k));
        }
        return new CraftPersistentDataContainer(tags, PDT_REG);
    }
    public static boolean hasCustomData(final ItemStack it) {
        return it instanceof CraftItemStack && ((CraftItemStack) it).handle.has(DataComponents.CUSTOM_DATA);
    }
    public static String getCustomData(final ItemStack it, final StringUtil.Split spl) {
        if (!(it instanceof final CraftItemStack cit)) return "";
        final CustomData cd = cit.handle.get(DataComponents.CUSTOM_DATA);
        if (cd == null || cd.isEmpty()) return "";
        final StringBuilder sb = new StringBuilder();
        final CompoundTag ct = cd.copyTag();
        for (final String sk : ct.keySet()) {
            sb.append(spl.get()).append(spl.mute(spl.join(sk, spl.mute(writeTag(ct.get(sk), spl)))));
        }
        return sb.isEmpty() ? "" : sb.substring(spl.get().length());
    }

    private static String writeTag(final Tag tg, final StringUtil.Split spl) {
        if (tg == null) return "";
        return tg.getId() + spl.get() + switch (tg) {
            case CompoundTag ct -> {
                final StringBuilder sb = new StringBuilder();
                for (final String sk : ct.keySet()) {
                    sb.append(spl.get()).append(spl.mute(spl.join(sk, spl.mute(writeTag(ct.get(sk), spl)))));
                }
                yield sb.isEmpty() ? "" : sb.substring(spl.get().length());
            }
            case NumericTag n -> n.box();
            case StringTag n -> n.value();
            case CollectionTag ct -> {
                final StringBuilder sb = new StringBuilder();
                for (final Tag t : ct) {
                    sb.append(spl.get()).append(spl.mute(writeTag(t, spl)));
                }
                yield sb.isEmpty() ? "" : sb.substring(spl.get().length());
            }
            default -> "";
        };
    }

    public static void setCustomData(final ItemStack it, final String data, final StringUtil.Split spl) {
        final CompoundTag ct = new CompoundTag();
        final String[] ctts = spl.split(data);
        for (int i = 0; i != ctts.length; i++) {
            final String[] cts = spl.split(spl.unmute(ctts[i]));
            if (!ClassUtil.check(cts, 2, false)) continue;
            ct.put(cts[0], readTag(spl.split(spl.unmute(cts[1])), spl));
        }
        if (ct.isEmpty()) return;
        final DataComponentPatch.Builder builder = DataComponentPatch.builder();
        builder.set(DataComponents.CUSTOM_DATA, CustomData.of(ct));
        if (it instanceof CraftItemStack) {
            ((CraftItemStack) it).handle.applyComponents(builder.build());
        }
    }

    private static Tag readTag(final String[] data, final StringUtil.Split spl) {
        if (!ClassUtil.check(data, 2, true)) return EndTag.INSTANCE;
        return switch (NumUtil.intOf(data[0], 0)) {
            case Tag.TAG_BYTE -> ByteTag.valueOf((byte) NumUtil.intOf(data[1], 0));
            case Tag.TAG_SHORT -> ShortTag.valueOf((short) NumUtil.intOf(data[1], 0));
            case Tag.TAG_INT -> IntTag.valueOf(NumUtil.intOf(data[1], 0));
            case Tag.TAG_FLOAT -> FloatTag.valueOf(NumUtil.floatOf(data[1], 0f));
            case Tag.TAG_DOUBLE -> DoubleTag.valueOf(NumUtil.doubleOf(data[1], 0d));
            case Tag.TAG_LONG -> LongTag.valueOf(NumUtil.longOf(data[1], 0l));
            case Tag.TAG_STRING -> StringTag.valueOf(data[1]);
            case Tag.TAG_BYTE_ARRAY -> {
                final byte[] ar = new byte[data.length - 1];
                for (int i = 0; i != ar.length; i++) {
                    ar[i] = (byte) NumUtil.intOf(data[i + 1], 0);
                }
                yield new ByteArrayTag(ar);
            }
            case Tag.TAG_INT_ARRAY -> {
                final int[] ar = new int[data.length - 1];
                for (int i = 0; i != ar.length; i++) {
                    ar[i] = NumUtil.intOf(data[i + 1], 0);
                }
                yield new IntArrayTag(ar);
            }
            case Tag.TAG_LONG_ARRAY -> {
                final long[] ar = new long[data.length - 1];
                for (int i = 0; i != ar.length; i++) {
                    ar[i] = NumUtil.longOf(data[i + 1], 0l);
                }
                yield new LongArrayTag(ar);
            }
            case Tag.TAG_LIST -> {
                final ListTag lt = new ListTag();
                for (int i = 1; i != data.length; i++) {
                    lt.add(readTag(spl.split(spl.unmute(data[i])), spl));
                }
                yield lt;
            }
            case Tag.TAG_COMPOUND -> {
                final CompoundTag ct = new CompoundTag();
                for (int i = 1; i != data.length; i++) {
                    final String[] cts = spl.split(spl.unmute(data[i]));
                    if (!ClassUtil.check(cts, 2, false)) continue;
                    ct.put(cts[0], readTag(spl.split(spl.unmute(cts[1])), spl));
                }
                yield ct;
            }
            default -> EndTag.INSTANCE;
        };
    }

    public static BlockType fastType(final World w, int x, int y, int z) {
        final ServerLevel sl = Craft.toNMS(w);
        final BlockState iBlockData = sl.getBlockState(new BlockPos(x, y, z));
        return Craft.fromNMS(iBlockData.getBlock());
    }

    public static BlockType fastType(final World w, final BVec bv) {
        final ServerLevel sl = Craft.toNMS(w);
        final BlockState iBlockData = sl.getBlockState(new BlockPos(bv.x, bv.y, bv.z));
        return Craft.fromNMS(iBlockData.getBlock());
    }

    @Deprecated
    public static Material getFastMat(final Location loc) {
        final ServerLevel sl = Craft.toNMS(loc.getWorld());
        final BlockState iBlockData = sl.getBlockState(new BlockPos(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ()));
        return iBlockData.getBukkitMaterial();
    }

    public static BlockType fastType(final Location loc) {
        final ServerLevel sl = Craft.toNMS(loc.getWorld());
        final BlockState iBlockData = sl.getBlockState(new BlockPos(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ()));
        return Craft.fromNMS(iBlockData.getBlock());
    }

    public static BlockData fastData(final World w, int x, int y, int z) {
        final ServerLevel sl = Craft.toNMS(w);
        final BlockState iBlockData = sl.getBlockState(new BlockPos(x, y, z));
        return iBlockData.asBlockData();
    }

    public static BlockData fastData(final World w, final BVec bv) {
        final ServerLevel sl = Craft.toNMS(w);
        final BlockState iBlockData = sl.getBlockState(new BlockPos(bv.x, bv.y, bv.z));
        return iBlockData.asBlockData();
    }

    public static BlockData fastData(final Location loc) {
        final ServerLevel sl = Craft.toNMS(loc.getWorld());
        final BlockState iBlockData = sl.getBlockState(new BlockPos(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ()));
        return iBlockData.asBlockData();
    }

    public static void fastType(final World w, final List<BlockPosition> poss, final BlockType bt) {
        final ServerLevel sl = Craft.toNMS(w);
        final BlockState bs = Craft.toNMS(bt).defaultBlockState();
        for (final BlockPosition bp : poss) {
            setNmsData(sl, new BlockPos(bp.blockX(), bp.blockY(), bp.blockZ()), bs);
        }
    }

    public static void fastData(final World w, final BVec bv, final BVec dims, final BlockData bd) {
        final ServerLevel sl = Craft.toNMS(w);
        final BlockState bs = Craft.toNMS(bd);
        for (int x_ = 0; x_ != dims.x; x_++) {
            for (int z_ = 0; z_ != dims.y; z_++) {
                for (int y_ = 0; y_ != dims.z; y_++) {
                    setNmsData(sl, new BlockPos(bv.x + x_, bv.y + y_, bv.z + z_), bs);
                }
            }
        }
    }

    //упрощенный вид
    private static final int FST_FLAGS = 2 | 16 | 1024;
    protected static void setNmsData(final ServerLevel sl, final BlockPos pos, final BlockState curr) {
        final BlockState old = sl.getBlockState(pos);
        if (old.hasBlockEntity() && curr.getBlock() != old.getBlock()) {
            sl.removeBlockEntity(pos);
        }
        final boolean success = sl.setBlock(pos, curr, FST_FLAGS); // NOTIFY | NO_OBSERVER | NO_PLACE (custom)
        if (success) sl.sendBlockUpdated(pos, old, curr, 3);
    }

    public static int getTps() {
        return MinecraftServer.TPS;
    }

    public static int getitemDespawnRate(final World w) { //skyworld
        return Craft.toNMS(w).spigotConfig.itemDespawnRate;
    }

    public static EntityType typeByClass(final Class<? extends LivingEntity> cls) {
        return CraftEntityTypes.getEntityTypeData(cls).entityType();
    }

    //bukkit : 0-8 hotbar 9-35 inventory, 39 helmet, 38 chestplate, 37 leggings, 36 boots, 40 offhand
    //nms ARMOR_SLOT_START 5-8, INV_SLOT_START 9-35,  hotbar 36-44, SHIELD_SLOT 45
    public static void sendFakeEquip(final Player p, final int nmsInventorySlot, final ItemStack item) {
//Ostrov.log_warn("sendFakeEquip " + playerInventorySlot + " " + item.getType());
        final ServerPlayer sp = Craft.toNMS(p); //5-шлем
        sp.connection.send(new ClientboundContainerSetSlotPacket(sp.inventoryMenu.containerId,
            sp.inventoryMenu.getStateId(), nmsInventorySlot, CraftItemStack.asNMSCopy(item)));
    }

    public static void sendChunkChange(final Player p, final Chunk chunk) {
        chunk.getWorld().refreshChunk(chunk.getX(), chunk.getZ());
        final ServerLevel ws = Craft.toNMS(p.getWorld());
        final LevelChunk nmsChunk = ws.getChunkIfLoaded(chunk.getX(), chunk.getZ());
        if (nmsChunk == null) return;
        final ClientboundLevelChunkWithLightPacket packet = new ClientboundLevelChunkWithLightPacket(
            nmsChunk, ws.getLightEngine(), null, null, true);
        sendPacket(p, packet);//toNMS(p).c.a(packet);//sendPacket(p, packet);
    }

    public static int getFullCD(final Player pl) {
        final ServerPlayer spl = ((CraftPlayer) pl).getHandle();
        return (int) spl.getCurrentItemAttackStrengthDelay();
    }

    public static void setCD(final Player pl, final float mul) {
        if (CD_FIELD == null) return;
        final ServerPlayer spl = ((CraftPlayer) pl).getHandle();
        try {CD_FIELD.set(spl, (int) (spl.getCurrentItemAttackStrengthDelay() * mul));
        } catch (IllegalAccessException e) {e.printStackTrace();}
    }

    public static void updateEqips(final LivingEntity le) {
        ((CraftLivingEntity) le).getHandle().detectEquipmentUpdates();
    }

    public static void swing(final LivingEntity le, final EquipmentSlot hand) {
        final net.minecraft.world.entity.LivingEntity ent = Craft.toNMS(le);
        try {if (SWING_FIELD.get(ent) instanceof
            final net.minecraft.world.entity.LivingEntity.SwingState ss) {
            while (ss.isSwinging()) ss.tick();}
        } catch (IllegalAccessException e) {e.printStackTrace();}
        le.swingHand(hand);
//        sendWorldPacket(le.getWorld(), new ClientboundAnimatePacket(Craft.toNMS(le), hand == EquipmentSlot.HAND ? 0 : 3));
    }

    public static void zoom(final Player pl, final float zoom) {
        final Abilities ab = new Abilities();
        ab.invulnerable = ab.flying = ab.mayfly = ab.instabuild
            = switch (pl.getGameMode())
        {case CREATIVE, SPECTATOR -> true; default -> false;};
        if (zoom > 10f) {
            final float rev = Math.max(21f-zoom, 1f);
            ab.setWalkingSpeed(rev * rev * -0.1f);
        } else ab.setWalkingSpeed(zoom * zoom / 10f);
        Nms.sendPacket(pl, new ClientboundPlayerAbilitiesPacket(ab));
    }

    public static void sendPacket(final Player p, final Packet<?> packet) {
//Ostrov.log_warn("sendPacket "+packet.getClass().getName());
        Craft.toNMS(p).connection.send(packet);
    }

    public static void sendWorldPacket(final World w, final Packet<?> packet) {
        for (final Player p : w.getPlayers()) Craft.toNMS(p).connection.send(packet);
    }

    public static void sendWorldPacket(final World w, final Predicate<Player> send, final Packet<?> packet) {
        for (final Player p : w.getPlayers()) if (send.test(p)) Craft.toNMS(p).connection.send(packet);
    }

    @SafeVarargs
    public static void sendPackets(final Player p, Packet<ClientGamePacketListener>... packets) {
        Craft.toNMS(p).connection.send(new ClientboundBundlePacket(Arrays.asList(packets)));
    }

    @SafeVarargs
    public static void sendWorldPackets(final World w, Packet<ClientGamePacketListener>... packets) {
        final ClientboundBundlePacket cbp = new ClientboundBundlePacket(Arrays.asList(packets));
        for (Player p : w.getPlayers()) Craft.toNMS(p).connection.send(cbp);
    }

    @SafeVarargs
    public static void sendWorldPackets(final World w, final Predicate<Player> send, Packet<ClientGamePacketListener>... packets) {
        final ClientboundBundlePacket cbp = new ClientboundBundlePacket(Arrays.asList(packets));
        for (Player p : w.getPlayers()) if (send.test(p)) Craft.toNMS(p).connection.send(cbp);
    }

}