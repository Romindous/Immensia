package ru.immensia.entities;

import javax.annotation.Nullable;
import java.util.*;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.*;
import io.papermc.paper.datacomponent.item.blocksattacks.DamageReduction;
import io.papermc.paper.event.player.PlayerShieldDisableEvent;
import io.papermc.paper.event.player.PlayerStopUsingItemEvent;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import io.papermc.paper.persistence.PersistentDataKey;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.keys.DamageTypeKeys;
import io.papermc.paper.registry.keys.tags.ItemTypeTagKeys;
import io.papermc.paper.registry.set.RegistrySet;
import net.kyori.adventure.sound.Sound;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.data.BlockData;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.PrepareSmithingEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import ru.immensia.Main;
import ru.immensia.MainLis;
import ru.immensia.boot.IStrap;
import ru.immensia.items.TrimCmd;
import ru.immensia.objects.Grave;
import ru.immensia.utils.EntityUtil;
import ru.immensia.utils.ItemUtil;
import ru.immensia.utils.strings.StringUtil;
import ru.immensia.utils.versions.Nms;

public class PvPManager implements Listener {

    public static final Set<ItemType> AXES = IStrap.getAll(ItemTypeTagKeys.AXES);
    public static final Set<ItemType> SPEARS = IStrap.getAll(ItemTypeTagKeys.SPEARS);
    public static final Set<ItemType> DUAL_HIT = Set.of(ItemType.DIAMOND_SWORD,
        ItemType.GOLDEN_SWORD, ItemType.IRON_SWORD, ItemType.WOODEN_SWORD, ItemType.COPPER_SWORD,
        ItemType.STONE_SWORD, ItemType.NETHERITE_SWORD, ItemType.TRIDENT);
    public static final Set<ItemType> CAN_BLOCK = Set.of(ItemType.DIAMOND_SWORD,
        ItemType.GOLDEN_SWORD, ItemType.IRON_SWORD, ItemType.WOODEN_SWORD,
        ItemType.COPPER_SWORD, ItemType.STONE_SWORD, ItemType.NETHERITE_SWORD,
        ItemType.NETHERITE_AXE, ItemType.STONE_AXE, ItemType.WOODEN_AXE, ItemType.IRON_AXE,
        ItemType.COPPER_AXE, ItemType.GOLDEN_AXE, ItemType.DIAMOND_AXE, ItemType.MACE);

    //weapons - disable shield if axe || (offhand empty && (run || crit || !shield))
    //weapon block breaks if !shield || axe

    private static final float MELEE_BREAK_SEC = 2f;
    private static final float CD_SCALE = 1.5f;
    private static final int DHIT_CLD = 3;
    private static final int BLCK_CLD = 0;
    private static final int HIT_DUR = 8;
    private static final int SPEAR_DELAY = 4;
    private static final float MIN_REACH = 0f;
    private static final float HITBOX_BUFF = 0.2f;
    private static final float CRIT_CHARGE = 0.85f;

    private static final UseCooldown STAB_USE_CD = UseCooldown
        .useCooldown(MELEE_BREAK_SEC * CD_SCALE).cooldownGroup(IStrap.key("stab_cd")).build();
    private static final PersistentDataKey<Boolean> STAB_PDC_KEY = PersistentDataKey
        .of(IStrap.key("stab"), PersistentDataType.BOOLEAN);
    private static final List<DamageReduction> BLOCK_REDS = ItemType.SHIELD
        .getDefaultData(DataComponentTypes.BLOCKS_ATTACKS).damageReductions();
    private static final DamageReduction DMG_RED = DamageReduction.damageReduction().type(RegistrySet.keySet(RegistryKey.DAMAGE_TYPE, DamageTypeKeys.MACE_SMASH,
            DamageTypeKeys.MOB_ATTACK, DamageTypeKeys.MOB_ATTACK_NO_AGGRO, DamageTypeKeys.MOB_PROJECTILE, DamageTypeKeys.PLAYER_ATTACK, DamageTypeKeys.SPEAR,
            DamageTypeKeys.THROWN, DamageTypeKeys.ARROW, DamageTypeKeys.WITHER_SKULL, DamageTypeKeys.WIND_CHARGE))
        .horizontalBlockingAngle(60).factor(1f).build();
    private static final BlocksAttacks MELEE_BLOCK = BlocksAttacks.blocksAttacks().blockDelaySeconds(0f)
        .disableSound(org.bukkit.Sound.BLOCK_COPPER_BULB_BREAK).blockSound(org.bukkit.Sound.BLOCK_COPPER_BULB_STEP)
        .disableCooldownScale(CD_SCALE)/*.bypassedBy(RegTag.BYPASSES_WEAPON.tagKey())*/.addDamageReduction(DMG_RED).build();

    public PvPManager() {
        reload();
    }

    public void reload() {
        Main.log("§2PvP включено!");
        HandlerList.unregisterAll(this);

        Bukkit.getPluginManager().registerEvents(this, Main.plug);
        Main.log("§6Активно улучшенное ПВП!");

        new TrimCmd();
        Grave.load();
    }

    public void onDisable() {
        Main.log("§6PvP выключено!");
    }

    private static final Map<UUID, Float> cooldowns = new HashMap<>();
    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onPreDmg(final PrePlayerAttackEntityEvent e) {
        if (!e.willAttack()) return;
        final Player damager = e.getPlayer();
        if (!(e.getAttacked() instanceof final LivingEntity target)) return;
        cooldowns.put(damager.getUniqueId(), damager.getAttackCooldown());
        if (!(target instanceof Mob) && !(target instanceof ArmorStand)) return;
        if (!ItemUtil.is(target.getEquipment().getItemInOffHand(), ItemType.SHIELD)) return;
        target.getWorld().playSound(Sound.sound(org.bukkit.Sound.ITEM_SHIELD_BLOCK,
            target, 0.8f, 0.8f), target);
        e.setCancelled(true);
        final EquipmentSlot hes = damager.getActiveItemUsedTime() == 0
            ? EquipmentSlot.HAND : damager.getActiveItemHand();
        final PlayerInventory inv = damager.getInventory();
        final ItemStack it = inv.getItem(hes);

        if (!it.hasData(DataComponentTypes.WEAPON)) {
            if (ItemUtil.isBlank(inv.getItem(hes.getOppositeHand()), false)
                && damager.isSprinting() && damager.getAttackCooldown() == 1f)
                breakShield(target);
            return;
        }

        final ItemType hand = it.getType().asItemType();
        if (AXES.contains(hand)) {
            breakShield(target);
            if (damager.getAttackCooldown() > CRIT_CHARGE) e.setCancelled(false);
        } else if (SPEARS.contains(hand) && damager.getActiveItemUsedTime() != 0) {
            breakShield(target);
            e.setCancelled(false);
        } else if (damager.getAttackCooldown() > CRIT_CHARGE
            || damager.isSprinting()) breakShield(target);
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onDmg(final EntityDamageByEntityEvent e) {
        if (!e.getEntityType().isAlive()) return; //не обрабатывать урон рамкам, опыту и провее

        switch (e.getCause()) {
            case ENTITY_ATTACK:
            case ENTITY_EXPLOSION:
            case ENTITY_SWEEP_ATTACK:
            case MAGIC:
            case PROJECTILE:
            case CRAMMING:
            case SUICIDE:
                break;
            default:
                return;
        }

        if (e.getDamage() == 0d) {
            e.setCancelled(true);
            return;
        }

        final DamageSource ds = e.getDamageSource();
        if (!(ds.getCausingEntity() instanceof final LivingEntity causing)) return;

        if (causing.getEntityId() == e.getEntity().getEntityId()) {
            e.setCancelled(true);
            return;
        }

        final int lvl;
        final Entity damager = ds.getDirectEntity();
        if (damager == null) return;
        switch (damager) {
            case final Trident tr:
                final ItemStack tit = tr.getItemStack();
                lvl = tit.getEnchantmentLevel(Enchantment.IMPALING);
                if (lvl == 0 || (!tr.isInRain() && !tr.isInWater())) break;
                e.setDamage(lvl * 2.5d + e.getDamage());
                break;
            case final LivingEntity le:
                if (le.getEquipment() == null) break;
                final ItemStack mhd = le.getEquipment().getItemInMainHand();
                lvl = mhd.getEnchantmentLevel(Enchantment.IMPALING);
                if (lvl == 0 || (!le.isInRain() && !le.isInWater())) break;
                e.setDamage(lvl * 2.5d + e.getDamage());
            default:
                break;
        }

        final LivingEntity target = (LivingEntity) e.getEntity();
        if (causing instanceof final Player pl) Main.sync(() -> EntityUtil.indicate(target.getEyeLocation(),
            (e.isCritical() ? "<red>✘" : "<gold>") + StringUtil.toSigFigs(e.getFinalDamage(), (byte) 1), pl), 1);

        if (target.getType() == EntityType.PLAYER) {//# v P
            if (damager instanceof final Player dmgrPl) {//P v P
                final PlayerInventory inv = dmgrPl.getInventory();
                final ItemStack hand = inv.getItemInMainHand();
                /*final Weapon wpn = hand.getData(DataComponentTypes.WEAPON);
                if (wpn != null && wpn.disableBlockingForSeconds() != MELEE_BREAK_SEC) {
                    hand.setData(DataComponentTypes.WEAPON, Weapon.weapon()
                        .itemDamagePerAttack(wpn.itemDamagePerAttack())
                        .disableBlockingForSeconds(MELEE_BREAK_SEC).build());
                    inv.setItemInMainHand(hand);
                }*/

                fallDmg(target, dmgrPl, e);

                if (DamageType.SPEAR.equals(ds.getDamageType()) && dmgrPl.getActiveItemUsedTime() != 0)
                    dmgrPl.getPersistentDataContainer().set(STAB_PDC_KEY, true);

                final Float cd = cooldowns.get(dmgrPl.getUniqueId());
                if (!(cd != null && cd > CRIT_CHARGE) || dmgrPl.getAttackCooldown() == 1f
                    || !dmgrPl.isSprinting() || !DUAL_HIT.contains(hand.getType().asItemType())) return;

                final ItemStack ofh = inv.getItemInOffHand();
                if (!DUAL_HIT.contains(ofh.getType().asItemType())) return;

                Main.sync(() -> {
                    final ItemStack noh = inv.getItemInOffHand();
                    if (dmgrPl.isValid() && target.isValid() && noh.equals(ofh)) {
                        target.setNoDamageTicks(-1);
                        final int cdi = Nms.getFullCD(dmgrPl);
                        inv.setItemInOffHand(inv.getItemInMainHand());
                        inv.setItemInMainHand(ofh);
                        Main.sync(() -> {
                            final int cdn = Nms.getFullCD(dmgrPl);
                            Nms.setCD(dmgrPl, Math.min(cd * (float) cdi / (float) cdn, CRIT_CHARGE));
                            dmgrPl.setSprinting(false);
                            dmgrPl.attack(target);
                            final ItemStack nmh = inv.getItemInMainHand().clone();
                            inv.setItemInMainHand(inv.getItemInOffHand());
                            inv.setItemInOffHand(nmh);
                            Nms.swing(dmgrPl, EquipmentSlot.OFF_HAND);
                        }, 1);
                    }
                }, DHIT_CLD);
                return;
            }
        } else if (target instanceof Mob || target instanceof ArmorStand) {// # v M
            if (damager instanceof final Player dmgrPl) {// P v M
                final PlayerInventory inv = dmgrPl.getInventory();
                final ItemStack hand = inv.getItemInMainHand();
                final Weapon wpn = hand.getData(DataComponentTypes.WEAPON);
                if (wpn != null && wpn.disableBlockingForSeconds() != MELEE_BREAK_SEC) {
                    hand.setData(DataComponentTypes.WEAPON, Weapon.weapon()
                        .itemDamagePerAttack(wpn.itemDamagePerAttack())
                        .disableBlockingForSeconds(MELEE_BREAK_SEC).build());
                    inv.setItemInMainHand(hand);
                }

                if (DamageType.SPEAR.equals(ds.getDamageType()) && dmgrPl.getActiveItemUsedTime() != 0)
                    dmgrPl.getPersistentDataContainer().set(STAB_PDC_KEY, true);

                final Float cd = cooldowns.get(dmgrPl.getUniqueId());
                if (!(cd != null && cd > CRIT_CHARGE) || dmgrPl.getAttackCooldown() == 1f
                    || !dmgrPl.isSprinting() || !DUAL_HIT.contains(hand.getType().asItemType())) return;

                final ItemStack ofh = inv.getItemInOffHand();
                if (!DUAL_HIT.contains(ofh.getType().asItemType())) return;

                Main.sync(() -> {
                    final ItemStack noh = inv.getItemInOffHand();
                    if (dmgrPl.isValid() && target.isValid() && noh.equals(ofh)) {
                        target.setNoDamageTicks(-1);
                        final int cdi = Nms.getFullCD(dmgrPl);
                        inv.setItemInOffHand(inv.getItemInMainHand());
                        inv.setItemInMainHand(ofh);
                        Main.sync(() -> {
                            final int cdn = Nms.getFullCD(dmgrPl);
                            Nms.setCD(dmgrPl, Math.min(cd * (float) cdi / (float) cdn, CRIT_CHARGE));
                            dmgrPl.setSprinting(false);
                            dmgrPl.attack(target);
                            final ItemStack nmh = inv.getItemInMainHand().clone();
                            inv.setItemInMainHand(inv.getItemInOffHand());
                            inv.setItemInOffHand(nmh);
                            Nms.swing(dmgrPl, EquipmentSlot.OFF_HAND);
                        }, 1);
                    }
                }, DHIT_CLD);
                return;
            }
        }

        if (damager instanceof final Mob mb) {// M v #
            final EntityEquipment eq = mb.getEquipment();
            final ItemStack hand = eq.getItemInMainHand();
            final Weapon wpn = hand.getData(DataComponentTypes.WEAPON);
            if (wpn != null && wpn.disableBlockingForSeconds() != MELEE_BREAK_SEC) {
                hand.setData(DataComponentTypes.WEAPON, Weapon.weapon()
                    .itemDamagePerAttack(wpn.itemDamagePerAttack())
                    .disableBlockingForSeconds(MELEE_BREAK_SEC).build());
                eq.setItemInMainHand(hand);
            }

            if (DamageType.SPEAR.equals(ds.getDamageType())
                && mb.getActiveItemUsedTime() != 0)
                mb.completeUsingActiveItem();

            if (target instanceof HumanEntity heTgt) {// M v P

                if (heTgt.isBlocking() && (wpn == null
                    || wpn.disableBlockingForSeconds() != MELEE_BREAK_SEC)) {
                    final ItemStack shld = heTgt.getActiveItem();
                    if (!ItemUtil.isBlank(shld, false)) {
                        final BlocksAttacks ba = shld.getData(DataComponentTypes.BLOCKS_ATTACKS);
                        if (ba != null && ba.disableCooldownScale() == MELEE_BLOCK.disableCooldownScale()) {
                            heTgt.setCooldown(shld, (int) (MELEE_BREAK_SEC * 20f));
                            heTgt.completeUsingActiveItem();
                        }
                    }
                }
            } else if (target instanceof Mob) {// M v M
                final ItemStack shd = target.getEquipment().getItemInOffHand();
                if (ItemUtil.is(shd, ItemType.SHIELD)) {
                    target.getWorld().playSound(Sound.sound(org.bukkit.Sound.ITEM_SHIELD_BLOCK,
                        target, 0.8f, 0.8f), target);
                    breakShield(target);
                    final ItemType tp = hand.getType().asItemType();
                    if (!AXES.contains(tp) && !(SPEARS.contains(tp)
                        && mb.getActiveItemUsedTime() != 0)) {
                        e.setDamage(0d);
                    }
                }
            }
        }
    }

    public static final float FALL_MUL = 0.4f;
    public static final float FALL_DST = 2f;
    public static final double Y_OFFSET = -0.4f;
    private static void fallDmg(final LivingEntity tgt, final LivingEntity dmgr, final EntityDamageByEntityEvent e) {
        final float fall = dmgr.getFallDistance();
        final AttributeInstance ai = dmgr.getAttribute(Attribute.SAFE_FALL_DISTANCE);
        if ((ai == null ? FALL_DST : (float) ai.getValue()) > fall) return;
        final float fd = fall * FALL_MUL;
        final BlockData bd = tgt.getLocation().add(0d, Y_OFFSET, 0d).getBlock().getBlockData();
        if (bd.getMaterial().isAir()) EntityUtil.effect(tgt,
            org.bukkit.Sound.ITEM_MACE_SMASH_AIR, 1.6f - 0.1f * fd, Particle.WHITE_SMOKE);
        else EntityUtil.effect(tgt, org.bukkit.Sound.ITEM_MACE_SMASH_AIR,
            1.6f - 0.1f * fd, Particle.DUST_PILLAR, bd);
        e.setDamage(e.getDamage() + fd);
        dmgr.setFallDistance(fd);
    }

    @EventHandler
    public void onSmith(final PrepareSmithingEvent e) {
        final SmithingInventory ci = e.getInventory();
        final ItemStack it = e.getResult();
        if (ItemUtil.isBlank(it, false)) return;
        final ItemStack tr = ci.getInputTemplate();
        if (tr == null) return;
        if (ItemType.NETHERITE_UPGRADE_SMITHING_TEMPLATE
            .equals(tr.getType().asItemType())) {
            final ItemArmorTrim itr = it.getData(DataComponentTypes.TRIM);
            if (itr == null) return;
            e.setResult(ItemUtil.trimMod(it, MainLis.matType(itr.armorTrim().getMaterial())));
            return;
        }
        final ItemStack in = ci.getInputMineral();
        e.setResult(ItemUtil.trimMod(it, in == null ? null : in.getType().asItemType()));
    }

    //weapons - disable shield if axe || (offhand empty && (run || crit || !shield))
    //weapon block breaks if !shield || axe
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = false)
    public void onCld(final PlayerShieldDisableEvent e) {
        if (!ItemUtil.is(e.getPlayer().getActiveItem(), ItemType.SHIELD)) return;
        switch (e.getDamager()) {
            case Player pl:
//                            pl.sendMessage("getAttackCooldown() = " + pl.getAttackCooldown()); всегда обновляет
                if (AXES.contains(pl.getInventory()
                    .getItemInMainHand().getType().asItemType())) break;
                if (ItemUtil.isBlank(pl.getInventory().getItemInOffHand(), false)
                    && (pl.getFallDistance() != 0 || pl.isSprinting())) break;
                e.setCooldown(0); e.setCancelled(true);
                break;
            case LivingEntity le:
                final EntityEquipment eq = le.getEquipment();
                if (eq == null) break;
                if (AXES.contains(eq.getItemInMainHand()
                    .getType().asItemType())) break;
                if (ItemUtil.isBlank(eq.getItemInOffHand(), false)) break;
                e.setCooldown(0); e.setCancelled(true);
                break;
            default: break;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public static void onClick(final PlayerInteractEvent e) {
        if (!e.getAction().isRightClick()) return;
        final ItemStack it = e.getItem();
        final EquipmentSlot hand = e.getHand();
        if (it == null || hand == null
            || !CAN_BLOCK.contains(it.getType().asItemType())) return;
        final PlayerInventory inv = e.getPlayer().getInventory();
        if (ItemUtil.is(inv.getItemInOffHand(), ItemType.SHIELD)) {
            if (!it.hasData(DataComponentTypes.BLOCKS_ATTACKS)) return;
            it.resetData(DataComponentTypes.BLOCKS_ATTACKS);
            inv.setItem(hand, it);
            return;
        }
        if (it.hasData(DataComponentTypes.BLOCKS_ATTACKS)) return;
        it.setData(DataComponentTypes.BLOCKS_ATTACKS, MELEE_BLOCK);
        inv.setItem(hand, it);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public static void onProj(final ProjectileHitEvent e) {
        //попадание было в живчика
        if (!(e.getHitEntity() instanceof final LivingEntity target)) return;
        target.setNoDamageTicks(0);
        if (!(target instanceof Mob) && !(target instanceof ArmorStand)) return;
        final ItemStack shd = target.getEquipment().getItemInOffHand();
        if (!ItemUtil.is(shd, ItemType.SHIELD)) return;
        target.getWorld().playSound(Sound.sound(org.bukkit.Sound.ITEM_SHIELD_BLOCK,
            target, 0.8f, 0.8f), target);
        switch (e.getEntity()) {
            case Trident ignored:
                breakShield(target);
                break;
            case AbstractArrow ar:
                if (ar.isCritical()) breakShield(target);
                else {
                    ar.setVelocity(ar.getVelocity().multiply(-0.2d));
                    e.setCancelled(true);
                }
                break;
            case Fireball ignored:
                breakShield(target);
                break;
            case Firework ignored:
                breakShield(target);
                break;
            case ShulkerBullet ignored:
                breakShield(target);
                break;
            default:
                break;
        }
    }

    private static void breakShield(LivingEntity target) {
        EntityUtil.effect(target, org.bukkit.Sound.ITEM_SHIELD_BREAK, 0.8f,
            Particle.ITEM, ItemType.SHIELD.createItemStack());
        target.getEquipment().setItemInOffHand(null);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = false)
    public void onRes(final EntityResurrectEvent e) {
        if (!e.isCancelled() || (!(e.getEntity() instanceof final Player p))) return;
        final PlayerInventory pi = p.getInventory();
        final int tsl = pi.first(Material.TOTEM_OF_UNDYING);
        if (tsl != -1) {
            pi.getItem(tsl).subtract();
            e.setCancelled(false);
        }
    }

    @EventHandler
    public static void onUse(final PlayerStopUsingItemEvent e) {
//        final SwingAnimation swa = e.getItem().getData(DataComponentTypes.SWING_ANIMATION);
//        if (swa == null || swa.type() != SwingAnimation.Animation.STAB) return;
        if (!SPEARS.contains(e.getItem().getType().asItemType())) return;
        final PersistentDataContainer pdc = e.getPlayer().getPersistentDataContainer();
        if (pdc.getOrDefault(STAB_PDC_KEY, false))
            e.getPlayer().setCooldown(STAB_USE_CD.cooldownGroup(), (int) (STAB_USE_CD.seconds() * 20f));
        pdc.set(STAB_PDC_KEY, false);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public static void onGet(final InventoryClickEvent e) {
        final Inventory inv = e.getClickedInventory();
        if (inv == null || inv.getType() != e.getView().getTopInventory().getType()) return;
        final ItemStack it = updatePvPItem(inv.getItem(e.getSlot()));
        if (it != null) inv.setItem(e.getSlot(), it);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public static void onGet(final EntityPickupItemEvent e) {
        final Item item = e.getItem();
        final ItemStack it = updatePvPItem(item.getItemStack());
        if (it != null) item.setItemStack(it);
    }

    public static @Nullable ItemStack updatePvPItem(final ItemStack it) {
//        Bukkit.broadcast(TCUtil.form("01-" + it));
        if (it == null) return null;
        boolean change = false;
        final SwingAnimation swa = it.getData(DataComponentTypes.ATTACK_ANIMATION);
        final boolean isStab = ItemUtil.is(it, ItemType.TRIDENT)
            || (swa != null && swa.type() == SwingAnimation.Animation.STAB);
        if (isStab) {
            final boolean spear = SPEARS.contains(it.getType().asItemType());
            it.setData(DataComponentTypes.ATTACK_ANIMATION, SwingAnimation.swingAnimation()
                .type(SwingAnimation.Animation.STAB).duration(HIT_DUR << 1).build());
            final AttackRange arg = ItemType.DIAMOND_SPEAR.getDefaultData(DataComponentTypes.ATTACK_RANGE);
            it.setData(DataComponentTypes.ATTACK_RANGE, AttackRange.attackRange()
                .hitboxMargin(arg.hitboxMargin() + (spear ? HITBOX_BUFF : 0f)).mobFactor(arg.mobFactor()).maxReach(arg.maxReach())
                .maxCreativeReach(arg.maxCreativeReach()).minReach(MIN_REACH).minCreativeReach(MIN_REACH).build());
            final ItemAttributeModifiers.Builder bld = ItemAttributeModifiers.itemAttributes();
            for (final ItemAttributeModifiers.Entry en : it.getData(DataComponentTypes.ATTRIBUTE_MODIFIERS).modifiers()) {
                if (Attribute.ATTACK_SPEED.equals(en.attribute())) continue;
                bld.addModifier(en.attribute(), en.modifier(), en.getGroup(), en.display());
            }
            for (final ItemAttributeModifiers.Entry en : it.getType().asItemType()
                .getDefaultData(DataComponentTypes.ATTRIBUTE_MODIFIERS).modifiers()) {
                if (!Attribute.ATTACK_SPEED.equals(en.attribute())) continue;
                final AttributeModifier mod = en.modifier();
                bld.addModifier(en.attribute(), new AttributeModifier(mod.getKey(),
                    mod.getAmount() * CRIT_CHARGE, mod.getOperation()), en.getGroup(), en.display());
            }
            it.setData(DataComponentTypes.ATTRIBUTE_MODIFIERS, bld.build());
            if (spear) it.setData(DataComponentTypes.USE_COOLDOWN, STAB_USE_CD);
            else it.setData(DataComponentTypes.PIERCING_WEAPON, PiercingWeapon.piercingWeapon().dismounts(true).dealsKnockback(true)
                .sound(org.bukkit.Sound.ITEM_SPEAR_ATTACK).hitSound(org.bukkit.Sound.ITEM_SPEAR_HIT).build());
            it.setData(DataComponentTypes.MINIMUM_ATTACK_CHARGE, CRIT_CHARGE);
            change = true;
        }
        final KineticWeapon kw = it.getData(DataComponentTypes.KINETIC_WEAPON);
        if (kw != null) {
            it.setData(DataComponentTypes.KINETIC_WEAPON, KineticWeapon.kineticWeapon().delayTicks(SPEAR_DELAY)
                .damageConditions(kw.damageConditions()).dismountConditions(kw.damageConditions()).knockbackConditions(kw.knockbackConditions())
                .forwardMovement(kw.forwardMovement()).damageMultiplier(kw.damageMultiplier()).sound(kw.sound()).hitSound(kw.hitSound()).build());
            change = true;
        }
        final Weapon wpn = it.getData(DataComponentTypes.WEAPON);
        if (wpn != null && wpn.disableBlockingForSeconds() != MELEE_BREAK_SEC) {
            it.setData(DataComponentTypes.WEAPON, Weapon.weapon()
                .itemDamagePerAttack(wpn.itemDamagePerAttack())
                .disableBlockingForSeconds(MELEE_BREAK_SEC).build());
            change = true;
        }
        /*if (ItemUtil.is(it, ItemType.MACE)) {
            it.setData(DataComponentTypes.ATTACK_RANGE, AttackRange.attackRange()
                .hitboxMargin(HITBOX_BUFF).mobFactor(1f).maxReach(3f)
                .maxCreativeReach(5f).minReach(MIN_REACH).minCreativeReach(MIN_REACH).build());
            change = true;
        }*/
        return change ? it : null;
        /*if (swa != null) {
            it.resetData(DataComponentTypes.SWING_ANIMATION);
            return it;
        }*/

    }

}
