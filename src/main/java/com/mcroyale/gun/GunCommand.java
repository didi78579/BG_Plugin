package com.mcroyale.gun;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * /gun give <총> [플레이어]
 * /gun ammo <탄약> [수량] [플레이어]
 * /gun part <파츠> [플레이어]
 * /gun kit <총> [플레이어]   총 + 탄창 3개 분량 탄약
 * /gun list
 * /gun reload
 */
public final class GunCommand implements TabExecutor {
    private final GunManager manager;
    private final Runnable reloadAction;

    public GunCommand(GunManager manager, Runnable reloadAction) {
        this.manager = manager;
        this.reloadAction = reloadAction;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) return usage(sender);
        GunRegistry reg = manager.registry();
        GunItems items = manager.items();
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "give" -> {
                if (args.length < 2) return usage(sender);
                GunDef gun = reg.gun(args[1]);
                if (gun == null) return error(sender, "없는 총입니다: " + args[1]);
                return giveTo(sender, args, 2, p -> PartsService.give(p, items.createGun(gun, true)), gun.name());
            }
            case "ammo" -> {
                if (args.length < 2) return usage(sender);
                AmmoType type = reg.ammo(args[1]);
                if (type == null) return error(sender, "없는 탄약입니다: " + args[1]);
                int amount = 60;
                int targetIdx = 2;
                if (args.length >= 3) {
                    try {
                        amount = Math.max(1, Integer.parseInt(args[2]));
                        targetIdx = 3;
                    } catch (NumberFormatException ignored) {
                    }
                }
                int total = amount;
                return giveTo(sender, args, targetIdx, p -> giveAmmo(p, items, type, total), type.name() + " " + amount + "발");
            }
            case "part" -> {
                if (args.length < 2) return usage(sender);
                AttachmentDef part = reg.part(args[1]);
                if (part == null) return error(sender, "없는 파츠입니다: " + args[1]);
                return giveTo(sender, args, 2, p -> PartsService.give(p, items.createPart(part)), part.name());
            }
            case "kit" -> {
                if (args.length < 2) return usage(sender);
                GunDef gun = reg.gun(args[1]);
                if (gun == null) return error(sender, "없는 총입니다: " + args[1]);
                AmmoType type = reg.ammo(gun.ammoId());
                return giveTo(sender, args, 2, p -> {
                    PartsService.give(p, items.createGun(gun, true));
                    giveAmmo(p, items, type, gun.magSize() * 3);
                }, gun.name() + " 세트");
            }
            case "list" -> {
                for (GunCategory cat : GunCategory.values()) {
                    List<String> names = new ArrayList<>();
                    for (GunDef g : reg.guns().values()) {
                        if (g.category() == cat) names.add(g.id());
                    }
                    sender.sendMessage(Component.text(cat.displayName() + ": ", NamedTextColor.GOLD)
                            .append(Component.text(String.join(", ", names), NamedTextColor.WHITE)));
                }
                sender.sendMessage(Component.text("탄약: ", NamedTextColor.GOLD)
                        .append(Component.text(String.join(", ", reg.ammoTypes().keySet()), NamedTextColor.WHITE)));
                sender.sendMessage(Component.text("파츠: ", NamedTextColor.GOLD)
                        .append(Component.text(String.join(", ", reg.parts().keySet()), NamedTextColor.WHITE)));
                return true;
            }
            case "pose" -> {
                if (!(sender instanceof Player p)) return error(sender, "플레이어만 쓸 수 있습니다.");
                String model = args.length >= 2 && args[1].equalsIgnoreCase("soldier") ? "mcroyale_gunner_soldier" : null;
                String err = manager.pose().preview(p, model);
                if (err != null) return error(sender, err);
                sender.sendMessage(Component.text("앞에 세운 마네킹이 파지 → 조준 사격 → 사격 → 장전 모션을 보여줍니다 (14초).", NamedTextColor.GREEN));
                return true;
            }
            case "reload" -> {
                reloadAction.run();
                sender.sendMessage(Component.text("총기 설정을 다시 불러왔습니다.", NamedTextColor.GREEN));
                return true;
            }
            default -> {
                return usage(sender);
            }
        }
    }

    private static void giveAmmo(Player p, GunItems items, AmmoType type, int amount) {
        int left = amount;
        while (left > 0) {
            int n = Math.min(64, left);
            PartsService.give(p, items.createAmmo(type, n));
            left -= n;
        }
    }

    private boolean giveTo(CommandSender sender, String[] args, int idx, Consumer<Player> action, String what) {
        Player target;
        if (args.length > idx) {
            target = Bukkit.getPlayerExact(args[idx]);
            if (target == null) return error(sender, "접속 중이 아닌 플레이어입니다: " + args[idx]);
        } else if (sender instanceof Player p) {
            target = p;
        } else {
            return error(sender, "콘솔에서는 플레이어 이름을 적어주세요.");
        }
        action.accept(target);
        sender.sendMessage(Component.text(target.getName() + "에게 " + what + " 지급", NamedTextColor.GREEN));
        return true;
    }

    private static boolean error(CommandSender sender, String msg) {
        sender.sendMessage(Component.text(msg, NamedTextColor.RED));
        return true;
    }

    private static boolean usage(CommandSender sender) {
        sender.sendMessage(Component.text("/gun give <총> [플레이어]", NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("/gun kit <총> [플레이어]  - 총 + 탄약 3탄창", NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("/gun ammo <탄약> [수량] [플레이어]", NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("/gun part <파츠> [플레이어]", NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("/gun list | /gun reload", NamedTextColor.YELLOW));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        GunRegistry reg = manager.registry();
        if (args.length == 1) return filter(List.of("give", "kit", "ammo", "part", "list", "pose", "reload"), args[0]);
        if (args.length == 2) {
            return switch (args[0].toLowerCase(Locale.ROOT)) {
                case "give", "kit" -> filter(new ArrayList<>(reg.guns().keySet()), args[1]);
                case "ammo" -> filter(new ArrayList<>(reg.ammoTypes().keySet()), args[1]);
                case "part" -> filter(new ArrayList<>(reg.parts().keySet()), args[1]);
                default -> List.of();
            };
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("ammo")) return filter(List.of("30", "60", "120"), args[2]);
        List<String> names = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) names.add(p.getName());
        return filter(names, args[args.length - 1]);
    }

    private static List<String> filter(List<String> options, String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String o : options) {
            if (o.toLowerCase(Locale.ROOT).startsWith(lower)) out.add(o);
        }
        return out;
    }
}
