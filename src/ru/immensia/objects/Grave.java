package ru.immensia.objects;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;
import com.destroystokyo.paper.ParticleBuilder;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Equippable;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.BlockType;
import org.bukkit.block.DecoratedPot;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.Transformation;
import org.joml.Vector3f;
import ru.immensia.Main;
import ru.immensia.utils.BlockUtil;
import ru.immensia.utils.ClassUtil;
import ru.immensia.utils.ItemUtil;
import ru.immensia.utils.NumUtil;
import ru.immensia.utils.locs.BVec;
import ru.immensia.utils.locs.LocFinder;
import ru.immensia.utils.locs.LocUtil;
import ru.immensia.utils.strings.TCUtil;

public class Grave {

    public static final Map<BVec, Grave> LOCS = new HashMap<>();
    public static final BlockData GRAVE = BlockType.DECORATED_POT.createBlockData();

    private static final Path FILE = Path.of(Main.plug.getDataFolder().getAbsolutePath(), "graves.yml");
    private static final String LOOT = "loot", EXTRA = "extra", NAME = "name", LOC = "loc", XP = "xp";
    private static final int Y_DIFF = 5;

    private final UUID id;
    private final BVec loc;
    private final String name;
    private final ItemStack[] items;

    private ArrayList<ItemStack> extra;
    private int xp;

    private static final Material[] SHERDS =
        {Material.PRIZE_POTTERY_SHERD, Material.SKULL_POTTERY_SHERD,
        Material.EXPLORER_POTTERY_SHERD, Material.HEARTBREAK_POTTERY_SHERD};
    private Grave(final BVec loc, final ItemStack[] items, final String name) {
        this(loc, items, name, UUID.randomUUID());
    }

    private Grave(final BVec loc, final ItemStack[] items, final String name, final UUID id) {
        this.id = id;
        this.items = items;
        this.name = name;
        this.loc = loc;
        LOCS.put(loc, this);
    }

    private void spawn() {
        final World w = loc.w();
        w.setBlockData(loc.x, loc.y, loc.z, GRAVE);
        if (w.getBlockState(loc.x, loc.y, loc.z) instanceof final DecoratedPot dp) {
            ClassUtil.shuffle(SHERDS);
            for (final DecoratedPot.Side s : DecoratedPot.Side.values()) {
                dp.setSherd(s, SHERDS[s.ordinal()]);
            }
        }

        w.spawn(loc.center(w).add(0d, 0.5d, 0d), TextDisplay.class, td -> {
            td.setAlignment(TextDisplay.TextAlignment.CENTER);
            td.setBillboard(Display.Billboard.CENTER);
            td.setDefaultBackground(false);
            td.setSeeThrough(true);
            td.setShadowed(true);
            final Transformation tm = td.getTransformation();
            td.setTransformation(new Transformation(tm.getTranslation(),
                tm.getLeftRotation(), new Vector3f(1.2f), tm.getLeftRotation()));
            td.text(TCUtil.form("<amber><b>" + name + "'s grave</b>\n<beige>[Click] - Pick Up"));
        });
        save();
    }

    private static final int COMB_DST = 10;
    public static Grave drop(final PlayerDeathEvent e) {
        final Player pl = e.getPlayer();
        final ItemStack[] its = pl.getInventory().getContents();
        if (its.length == 0 || isEmpty(its)) return null;
        for (final Grave gr : LOCS.values()) {
            if (gr.loc.distAbs(pl.getLocation()) > COMB_DST
                || !pl.getName().equals(gr.name)) continue;
            if (gr.extra == null) gr.extra = new ArrayList<>(its.length);
            for (final ItemStack it : its) {
                if (ItemUtil.isBlank(it, false)) continue;
                gr.extra.add(it);
            }
            gr.xp += pl.calculateTotalExperiencePoints() >> 1;
            gr.save();
            e.setDroppedExp(0);
            e.getDrops().clear();
            return gr;
        }

        final BVec plc = BVec.of(pl);
        final int tgtY = Math.clamp(plc.y, pl.getWorld().getMinHeight(), pl.getWorld().getMaxHeight());
        final BVec close = new LocFinder(plc, new LocFinder.Check[]{
            (LocFinder.TypeCheck) (bt, y) -> bt.hasCollision() && bt.isOccluding() && NumUtil.abs(tgtY - y) < Y_DIFF,
            (LocFinder.TypeCheck) (bt, y) -> LocUtil.isPassable(bt) && !(bt instanceof Levelled) && NumUtil.abs(tgtY - y) < Y_DIFF
        })
            .find(LocFinder.DYrect.BOTH, 10, 1);
        final BVec far = close == null ? new LocFinder(plc, new LocFinder.Check[]{
            (LocFinder.TypeCheck) (bt, y) -> bt.hasCollision() && bt.isOccluding(),
            (LocFinder.TypeCheck) (bt, y) -> LocUtil.isPassable(bt) && !(bt instanceof Levelled)
        })
            .find(LocFinder.DYrect.BOTH, 10, 1) : close;
        if (far == null) {
            pl.sendMessage(TCUtil.form(Main.PREFIX + "You died at: §7(§6"
                + plc.x + "§7, §6" + plc.y + "§7, §6" + plc.z + "§7)"));
            return null;
        }
        pl.sendMessage(TCUtil.form(Main.PREFIX + "Your grave spawned at: §7(§6"
            + plc.x + "§7, §6" + plc.y + "§7, §6" + plc.z + "§7)"));
        final Grave gr = new Grave(far, its, pl.getName());
        gr.xp = pl.calculateTotalExperiencePoints() >> 1;
        gr.spawn();
        e.setDroppedExp(0);
        e.getDrops().clear();
        return gr;
    }

    private static boolean isEmpty(final ItemStack[] its) {
        for (final ItemStack it : its)
            if (!ItemUtil.isBlank(it, false)) return false;
        return true;
    }


    public static void load() {
        try {Files.createFile(FILE);} catch (IOException e) {}
        final YamlConfiguration gcf = YamlConfiguration.loadConfiguration(FILE.toFile());
        int cnt = 0;
        for (final String gs : gcf.getKeys(false)) {
            final ConfigurationSection cs = gcf.getConfigurationSection(gs);
            final Grave gr = new Grave(BVec.parse(cs.getString(LOC)), cs.getStringList(LOOT).stream()
                .map(is -> ItemUtil.parse(is)).toArray(i -> new ItemStack[i]),
                cs.getString(NAME), UUID.fromString(gs));
            gr.xp = cs.getInt(XP, 0);
            if (cs.contains(EXTRA)) {
                gr.extra = cs.getStringList(EXTRA).stream().map(ItemUtil::parse)
                    .collect(Collectors.toCollection(ArrayList::new));
            }
            cnt++;
        }
        if (cnt != 0) Main.log("<beige>Loaded " + cnt + " graves!");
    }

    public void pickup(final Player p) {
        final World w = p.getWorld();
        final Location clc = loc.center(w);
        new ParticleBuilder(Particle.BLOCK).location(clc).offset(0.4d, 0.4d, 0.4d)
            .speed(0.2).count(20).data(GRAVE).receivers(20).spawn();
        w.playSound(clc, GRAVE.getSoundGroup().getBreakSound(), 1f, 0.8f);
        w.setBlockData(loc.x, loc.y, loc.z, BlockUtil.air);
        final TextDisplay td = LocUtil.getClsChEnt(loc, 10, TextDisplay.class, null);
        if (td != null) td.remove();

        w.spawn(clc, ExperienceOrb.class, xo -> xo.setExperience(xp));

        final PlayerInventory inv = p.getInventory();
        final ItemStack[] plits = inv.getContents();
        final LinkedList<ItemStack> itq = new LinkedList<>();
        if (extra != null) itq.addAll(extra);
        if (p.getName().equals(name)) {
            final int max = Math.min(plits.length, items.length);
            for (int i = 0; i != max; i++) {
                if (ItemUtil.isBlank(plits[i], false)) {
                    if (ItemUtil.isBlank(items[i], false)) {
                        plits[i] = itq.pollLast();
                    } else plits[i] = items[i];
                } else if (!ItemUtil.isBlank(items[i], false)) {
                    itq.add(plits[i]);
                    plits[i] = items[i];
                }
            }
            for (int i = max; i != items.length; i++)
                itq.add(items[i]);
        } else for (final ItemStack it : items)
            if (!ItemUtil.isBlank(it, false)) itq.add(it);

        inv.setContents(plits);
        for (final EquipmentSlot es : EquipmentSlot.values()) {
            if (!es.isArmor() || !p.canUseEquipmentSlot(es)) continue;
            final ItemStack it = inv.getItem(es);
            final Equippable eq = it.getData(DataComponentTypes.EQUIPPABLE);
            if (eq == null || eq.slot() != es) {
                itq.add(it); inv.setItem(es, ItemUtil.air);
            }
        }
        ItemUtil.giveItemsTo(p, itq.toArray(i -> new ItemStack[i]));

        remove();
    }

    private void remove() {
        LOCS.remove(loc);
        final YamlConfiguration gcf = YamlConfiguration.loadConfiguration(FILE.toFile());
        gcf.set(id.toString(), null);
        try {gcf.save(FILE.toFile());} catch (IOException e) {}
    }

    private void save() {
        final YamlConfiguration gcf = YamlConfiguration.loadConfiguration(FILE.toFile());
        final ConfigurationSection cs = gcf.createSection(id.toString());
        cs.set(NAME, name); cs.set(XP, xp); cs.set(LOC, loc.toString());
        cs.set(LOOT, Arrays.stream(items).map(ItemUtil::write).toList());
        if (extra != null) cs.set(EXTRA, extra.stream().map(ItemUtil::write).toList());
        try {gcf.save(FILE.toFile());} catch (IOException e) {}
    }
}