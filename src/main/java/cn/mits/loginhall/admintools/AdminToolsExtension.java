package cn.mits.loginhall.admintools;

import cn.mits.loginhall.api.LobbyExtension;
import net.kyori.adventure.text.Component;
import net.minestom.server.MinecraftServer;
import net.minestom.server.command.CommandSender;
import net.minestom.server.command.builder.Command;
import net.minestom.server.command.builder.arguments.ArgumentType;
import net.minestom.server.command.builder.suggestion.SuggestionEntry;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.Player;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.Locale;

public final class AdminToolsExtension implements LobbyExtension {
    private final BridgeClient bridge = new BridgeClient();
    private final Path auditFile = Path.of("plugins", "Login-Hall-AdminTools", "audit.log");

    @Override
    public void onEnable() throws Exception {
        LobbyApiCompatibility.verify();
        var manager = MinecraftServer.getCommandManager();
        manager.register(backCommand());
        manager.register(gameModeCommand());
        manager.register(sayCommand());
        manager.register(tellCommand());
        manager.register(kickCommand());
        manager.register(killCommand());
        System.out.println("[Login-Hall-AdminTools] Registered /back, /pgamemode, /psay, /ptell, /pkick and /pkill.");
    }

    @Override
    public void onDisable() {
        var manager = MinecraftServer.getCommandManager();
        for (String name : new String[]{"back", "pgamemode", "psay", "ptell", "pkick", "pkill"}) {
            Command command = manager.getCommand(name);
            if (command != null) manager.unregister(command);
        }
    }

    private Command backCommand() {
        Command command = new Command("back");
        command.setDefaultExecutor((sender, context) -> {
            Player player = requirePlayer(sender);
            if (player == null) return;
            player.teleport(player.getRespawnPoint());
            player.sendMessage(Component.text("已返回大厅出生点。"));
            audit(player, "back", player.getUsername());
        });
        return command;
    }

    private Command gameModeCommand() {
        Command command = new Command("pgamemode");
        var mode = ArgumentType.Enum("mode", GameMode.class);
        var target = playerArgument("player");
        command.setDefaultExecutor((sender, context) ->
                sender.sendMessage(Component.text("用法：/pgamemode <模式> [玩家]")));
        command.addSyntax((sender, context) -> {
            Player actor = requireAuthorized(sender);
            if (actor == null) return;
            applyGameMode(actor, context.get(mode), actor);
        }, mode);
        command.addSyntax((sender, context) -> {
            Player actor = requireAuthorized(sender);
            if (actor == null) return;
            Player selected = findPlayer(context.get(target));
            if (selected == null) {
                actor.sendMessage(Component.text("玩家不在线。"));
                return;
            }
            applyGameMode(actor, context.get(mode), selected);
        }, mode, target);
        return command;
    }

    private void applyGameMode(Player actor, GameMode mode, Player target) {
        if (!target.setGameMode(mode)) {
            actor.sendMessage(Component.text("游戏模式未能更改（可能被事件取消）。"));
            return;
        }
        target.sendMessage(Component.text("你的游戏模式已更改为 " + mode.name() + "。"));
        if (!actor.equals(target)) actor.sendMessage(Component.text("已将 " + target.getUsername()
                + " 的游戏模式更改为 " + mode.name() + "。"));
        audit(actor, "pgamemode:" + mode.name(), target.getUsername());
    }

    private Command sayCommand() {
        Command command = new Command("psay");
        var message = ArgumentType.StringArray("message");
        command.setDefaultExecutor((sender, context) ->
                sender.sendMessage(Component.text("用法：/psay <消息>")));
        command.addSyntax((sender, context) -> {
            Player actor = requireAuthorized(sender);
            if (actor == null) return;
            String text = String.join(" ", context.get(message)).trim();
            if (text.isEmpty()) {
                actor.sendMessage(Component.text("消息不能为空。"));
                return;
            }
            Component broadcast = Component.text("[管理] " + actor.getUsername() + "： " + text);
            MinecraftServer.getConnectionManager().getOnlinePlayers()
                    .forEach(player -> player.sendMessage(broadcast));
            audit(actor, "psay", text);
        }, message);
        return command;
    }

    private Command tellCommand() {
        Command command = new Command("ptell");
        var target = playerArgument("player");
        var message = ArgumentType.StringArray("message");
        command.setDefaultExecutor((sender, context) ->
                sender.sendMessage(Component.text("用法：/ptell <玩家> <消息>")));
        command.addSyntax((sender, context) -> {
            Player actor = requireAuthorized(sender);
            if (actor == null) return;
            Player recipient = findPlayer(context.get(target));
            if (recipient == null) {
                actor.sendMessage(Component.text("玩家不在线。"));
                return;
            }
            String text = String.join(" ", context.get(message)).trim();
            if (text.isEmpty()) {
                actor.sendMessage(Component.text("消息不能为空。"));
                return;
            }
            recipient.sendMessage(Component.text("[来自管理员 " + actor.getUsername() + "] " + text));
            actor.sendMessage(Component.text("已向 " + recipient.getUsername() + " 发送消息。"));
            audit(actor, "ptell", recipient.getUsername() + ": " + text);
        }, target, message);
        return command;
    }

    private Command kickCommand() {
        Command command = new Command("pkick");
        var target = playerArgument("player");
        var reason = ArgumentType.StringArray("reason");
        command.setDefaultExecutor((sender, context) ->
                sender.sendMessage(Component.text("用法：/pkick <玩家> [原因]")));
        command.addSyntax((sender, context) -> kick(requireAuthorized(sender),
                context.get(target), "被管理员踢出服务器。"), target);
        command.addSyntax((sender, context) -> kick(requireAuthorized(sender),
                context.get(target), String.join(" ", context.get(reason))), target, reason);
        return command;
    }

    private void kick(Player actor, String targetName, String reason) {
        if (actor == null) return;
        Player target = findPlayer(targetName);
        if (target == null) {
            actor.sendMessage(Component.text("玩家不在线。"));
            return;
        }
        String safeReason = reason == null || reason.isBlank() ? "被管理员踢出服务器。" : reason.trim();
        target.kick(Component.text(safeReason));
        actor.sendMessage(Component.text("已踢出玩家 " + targetName + "。"));
        audit(actor, "pkick", targetName + ": " + safeReason);
    }

    private Command killCommand() {
        Command command = new Command("pkill");
        var target = playerArgument("player");
        command.setDefaultExecutor((sender, context) ->
                sender.sendMessage(Component.text("用法：/pkill <玩家>")));
        command.addSyntax((sender, context) -> {
            Player actor = requireAuthorized(sender);
            if (actor == null) return;
            Player victim = findPlayer(context.get(target));
            if (victim == null) {
                actor.sendMessage(Component.text("玩家不在线。"));
                return;
            }
            victim.setHealth(0.0f);
            actor.sendMessage(Component.text("已击杀玩家 " + victim.getUsername() + "。"));
            audit(actor, "pkill", victim.getUsername());
        }, target);
        return command;
    }

    private net.minestom.server.command.builder.arguments.Argument<String> playerArgument(String id) {
        var argument = ArgumentType.Word(id);
        argument.setSuggestionCallback((sender, context, suggestion) ->
                MinecraftServer.getConnectionManager().getOnlinePlayers().forEach(player ->
                        suggestion.addEntry(new SuggestionEntry(player.getUsername()))));
        return argument;
    }

    private Player requirePlayer(CommandSender sender) {
        if (sender instanceof Player player) return player;
        sender.sendMessage(Component.text("此命令只能由玩家执行。"));
        return null;
    }

    private Player requireAuthorized(CommandSender sender) {
        Player player = requirePlayer(sender);
        if (player == null) return null;
        if (!this.bridge.isAuthorized(player.getUsername())) {
            player.sendMessage(Component.text("你需要先登录 NekoGate，并拥有 OP 权限才能使用此管理命令。"));
            audit(player, "authorization-denied", "privileged-command");
            return null;
        }
        return player;
    }

    private Player findPlayer(String name) {
        if (name == null) return null;
        return MinecraftServer.getConnectionManager().getOnlinePlayers().stream()
                .filter(player -> player.getUsername().equalsIgnoreCase(name))
                .findFirst().orElse(null);
    }

    private void audit(Player actor, String action, String detail) {
        String safeActor = clean(actor.getUsername());
        String safeAction = clean(action);
        String safeDetail = clean(detail);
        String line = Instant.now() + "\t" + safeActor + "\t" + safeAction + "\t" + safeDetail
                + System.lineSeparator();
        try {
            Files.createDirectories(this.auditFile.getParent());
            Files.writeString(this.auditFile, line, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.APPEND);
        } catch (IOException error) {
            System.err.println("[Login-Hall-AdminTools] Could not write audit log: " + error.getMessage());
        }
    }

    private static String clean(String value) {
        return value == null ? "" : value.replace('\t', ' ').replace('\r', ' ').replace('\n', ' ');
    }
}
