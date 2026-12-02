package ru.immensia.objects;

import java.util.*;
import io.papermc.paper.registry.keys.tags.BlockTypeTagKeys;
import io.papermc.paper.registry.keys.tags.ItemTypeTagKeys;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockType;
import org.bukkit.block.DecoratedPot;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ItemType;
import org.bukkit.util.Transformation;
import org.jetbrains.annotations.NotNull;
import org.joml.Vector3f;
import ru.immensia.Main;
import ru.immensia.boot.IStrap;
import ru.immensia.utils.ClassUtil;
import ru.immensia.utils.ItemUtil;
import ru.immensia.utils.locs.BVec;
import ru.immensia.utils.locs.LocFinder;
import ru.immensia.utils.locs.LocUtil;
import ru.immensia.utils.strings.TCUtil;

public class Loot {

    public static final Map<BVec, Loot> LOCS = new HashMap<>();
    public static final BlockData GRAVE = BlockType.DECORATED_POT.createBlockData();

    private static final LocFinder.Check[] CHECKS = {
        (LocFinder.TypeCheck) (bt, y) -> bt.hasCollision() && bt.isOccluding(),
        (LocFinder.TypeCheck) (bt, y) -> LocUtil.isPassable(bt) && !(bt instanceof Levelled)
    };

    private final UUID id;
    private final BVec loc;
    private final String name;
    private final ItemStack[] items;

    private ArrayList<ItemStack> extra;
    private int xp;

    private static final Material[] SHERDS =
        {Material.PRIZE_POTTERY_SHERD, Material.SKULL_POTTERY_SHERD,
        Material.EXPLORER_POTTERY_SHERD, Material.HEARTBREAK_POTTERY_SHERD};
    private Loot(final BVec loc, final ItemStack[] items, final String name) {
        this.id = UUID.randomUUID();
        this.items = items;
        this.name = name;
        this.loc = loc;
        LOCS.put(loc, this);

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
        //TODO save in file
    }

    private static final int COMB_DST = 10;
    public static Loot drop(final PlayerDeathEvent e) {
        final Player pl = e.getPlayer();
        for (final Loot lt : LOCS.values()) {
            if (lt.loc.distAbs(pl.getLocation()) > COMB_DST
                || !pl.getName().equals(lt.name)) continue;
            final ItemStack[] its = pl.getInventory().getContents();
            if (lt.extra == null) lt.extra = new ArrayList<>(its.length);
            else for (final ItemStack it : its) {
                if (ItemUtil.isBlank(it, false)) continue;
                lt.extra.add(it);
            }
            //TODO save in file
            return lt;
        }

        final BVec plc = BVec.of(pl);
        pl.sendMessage(TCUtil.form(Main.PREFIX + "You died at:\n§7(§6"
            + plc.x + "§7, §6" + plc.y + "§7, §6" + plc.z + "§7)"));

        final BVec loc = new LocFinder(plc, CHECKS)
            .find(LocFinder.DYrect.BOTH, 1, 1);
        if (loc == null) return null;
        final Loot lt = new Loot(loc, pl.getInventory().getContents(), pl.getName());
        lt.xp = pl.calculateTotalExperiencePoints() >> 1;
        return lt;
    }

    public void pickup(final Player p, final Block b) {
        final ItemStack[] plits = p.getInventory().getContents();
        if (p.getName().equals(name)) {
            final LinkedList<ItemStack> itq = new LinkedList<>();
            if (extra != null) itq.addAll(extra);
            final int max = Math.min(plits.length, items.length);
            for (int i = 0; i != max; i++) {
                if (ItemUtil.isBlank(plits[i], false)) {
                    if (ItemUtil.isBlank(items[i], false)) {
                        plits[i] = itq.removeLast();
                    } else plits[i] = items[i];
                } else if (!ItemUtil.isBlank(items[i], false)) {
                    itq.add(plits[i]);
                    plits[i] = items[i];
                }
            }
        }
    }
}