package ru.immensia.items;

import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import com.mojang.brigadier.Command;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemArmorTrim;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import ru.immensia.Main;
import ru.immensia.MainLis;
import ru.immensia.cmds.OCmdBuilder;
import ru.immensia.cmds.Resolver;
import ru.immensia.utils.ItemUtil;

public class TrimCmd {

    public TrimCmd() {
        final String group = "slots";
        new OCmdBuilder("trim", "/trim [slots]").run(cntx -> {
                final CommandSender cs = cntx.getSource().getSender();
                if (!(cs instanceof final Player pl)) {
                    cs.sendMessage("§eNot a console command!");
                    return 0;
                }

                if (!cs.isOp()) {
                    pl.sendMessage("§cOnly for OPs!");
                    return 0;
                }

                retrim(pl, EquipmentSlotGroup.ANY);

                pl.sendMessage("§7All equipped items retrimmed!");
                return Command.SINGLE_SUCCESS;
            })
            .then(Resolver.string(group)).suggest(cntx -> {
                if (!cntx.getSource().getSender().isOp()) return Set.of();
                return Stream.of(EquipmentSlotGroup.MAINHAND, EquipmentSlotGroup.OFFHAND,
                        EquipmentSlotGroup.BODY, EquipmentSlotGroup.HEAD, EquipmentSlotGroup.CHEST,
                        EquipmentSlotGroup.LEGS, EquipmentSlotGroup.FEET, EquipmentSlotGroup.ANY)
                    .map(EquipmentSlotGroup::toString).collect(Collectors.toSet());
            }, true).run(cntx -> {
                final CommandSender cs = cntx.getSource().getSender();
                if (!(cs instanceof final Player pl)) {
                    cs.sendMessage("§eNot a console command!");
                    return 0;
                }

                if (!cs.isOp()) {
                    pl.sendMessage("§cOnly for OPs!");
                    return 0;
                }

                final EquipmentSlotGroup esg = EquipmentSlotGroup.getByName(Resolver.string(cntx, group));
                if (esg == null) {
                    pl.sendMessage("§cNot a group!");
                    return 0;
                }

                retrim(pl, esg);

                pl.sendMessage("§7Items in group §e" + esg.toString() + " §7retrimmed!");
                return Command.SINGLE_SUCCESS;
            })
            .description("Armor trim fix command")
            .register(Main.mgr);
    }

    private static void retrim(Player pl, EquipmentSlotGroup esg) {
        final PlayerInventory inv = pl.getInventory();
        for (final EquipmentSlot es : EquipmentSlot.values()) {
            if (!esg.test(es)) continue;
            final ItemStack it = inv.getItem(es);
            final ItemArmorTrim tr = it.getData(DataComponentTypes.TRIM);
            if (tr == null) continue;
            inv.setItem(es, ItemUtil.trimMod(it,
                MainLis.matType(tr.armorTrim().getMaterial())));
        }
    }
}
