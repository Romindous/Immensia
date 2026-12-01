package ru.immensia.objects;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import io.papermc.paper.registry.keys.tags.BlockTypeTagKeys;
import io.papermc.paper.registry.keys.tags.ItemTypeTagKeys;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.BlockType;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import ru.immensia.boot.IStrap;
import ru.immensia.utils.locs.BVec;
import ru.immensia.utils.locs.LocFinder;
import ru.immensia.utils.locs.LocUtil;

public class Loot {

    public static final Map<BVec, Loot> LOCS = new HashMap<>();

    private static final LocFinder.Check[] CHECKS = {
        (LocFinder.TypeCheck) (bt, y) -> bt.hasCollision() && bt.isOccluding(),
        (LocFinder.TypeCheck) (bt, y) -> LocUtil.isPassable(bt) && !(bt instanceof Levelled)
    };

    private final UUID id;
    private final ItemStack[] items;

    private BVec loc;

    private Loot(final Player pl) {
        id = UUID.randomUUID();
        items = pl.getInventory().getContents();
        final BVec cloc = new LocFinder(BVec.of(pl), CHECKS)
            .find(LocFinder.DYrect.BOTH, 1, 1);
    }

    public Loot drop(final Player pl) {
        for (final Loot lt : LOCS.values()) {

        }
    }
}