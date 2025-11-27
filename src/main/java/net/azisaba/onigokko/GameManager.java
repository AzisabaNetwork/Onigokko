package net.azisaba.onigokko;

import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class GameManager {

    private final Onigokko plugin;
    private GameState state = GameState.WAITING;
    // 参加者リスト
    private final Set<UUID> players = new HashSet<>();
    // 追跡者リスト(いわゆる鬼)
    private final Set<UUID> tracker =  new HashSet<>();
    // 捕まった人
    private final Set<UUID> jailed = new HashSet<>();

    // 最小プレイヤー数
    // TODO: Configからプレイヤー数を設定できるようにする
    private static final int MIN_PLAYERS = 2;
    // ゲーム時間
    private static final int GAME_TIME_SECONDS = 120;
    // 牢屋の座標
    // TODO: Configから座標を設定できるようにする
    private Location jailLocation;

    private int currentTimeLeft = 0;

    private BossBar timerBar;
    private BukkitRunnable gameTask;

    public GameManager(Onigokko plugin) {
        this.plugin = plugin;
        if (!Bukkit.getWorlds().isEmpty()) {
            this.jailLocation = Bukkit.getWorlds().get(0).getSpawnLocation();
        }
    }

    public void entryGame(Player player) {
        if (!state.equals(GameState.WAITING)) {
            sendMessage(player, "&c現在はエントリーできません");
            return;
        }
        if (players.contains(player.getUniqueId())) {
            sendMessage(player, "&c既にエントリーしています");
            return;
        }
        players.add(player.getUniqueId());
        broadcast("&a" + player.getName() + "がエントリーしました &7(" + players.size() + "人参加)");
        if (players.size() >= MIN_PLAYERS) {
            startGame();
        }
        for (UUID uuid : players) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) updateScoreboard(p);
        }
    }

    public void startGame() {
        if (timerBar != null) {
            timerBar.removeAll();
        }
        state = GameState.RUNNING;
        broadcast("&dゲームが開始されました");
        UUID trackerUUID = players.iterator().next();
        tracker.add(trackerUUID);
        timerBar = Bukkit.createBossBar("残り時間: " + GAME_TIME_SECONDS, BarColor.BLUE, BarStyle.SOLID);

        for (UUID uuid : players) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                timerBar.addPlayer(player);
                if (tracker.contains(uuid)) {
                    sendMessage(player, "&cあなたは'鬼'となりました！");
                    sendMessage(player, "&c逃走者をどんどん捕まえよう！");
                } else {
                    sendMessage(player, "&bあなたは'逃走者'となりました！");
                    sendMessage(player, "&b今すぐ逃げてください！");
                }
            }
        }
        startTimer();
    }

    private void startTimer() {
        if (gameTask != null && !gameTask.isCancelled()) {
            gameTask.cancel();
        }
        currentTimeLeft = GAME_TIME_SECONDS;
        gameTask = new BukkitRunnable() {
            @Override
            public void run() {
                if (state != GameState.RUNNING) {
                    this.cancel();
                    return;
                }
                if (currentTimeLeft <= 0) {
                    stopGame("&b&lタイムアップ！ 逃走者が勝利しました！");
                    this.cancel();
                    return;
                }
                timerBar.setTitle("残り時間: " + currentTimeLeft + "秒");
                double progress = (double) currentTimeLeft / GAME_TIME_SECONDS;
                if (progress >= 1.0) progress = 1.0;
                if (progress <= 0.0) progress = 0.0;
                timerBar.setProgress(progress);

                if (currentTimeLeft <= 5) {
                    for (UUID uuid : players) {
                        Player player = Bukkit.getPlayer(uuid);
                        if (player != null) {
                            player.sendTitle("§c" + currentTimeLeft, "", 0, 25, 0);
                            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 2f);
                        }
                    }
                    timerBar.setColor(BarColor.RED);
                } else {
                    timerBar.setColor(BarColor.BLUE);
                }
                for (UUID uuid : players) {
                    Player p = Bukkit.getPlayer(uuid);
                    if (p != null) {
                        updateScoreboard(p);
                    }
                }
                sendGameActionBar();
                currentTimeLeft--;
            }
        };
        gameTask.runTaskTimer(plugin, 0L, 20L);
    }

    public void updateScoreboard(Player player) {
        Scoreboard board = Bukkit.getScoreboardManager().getNewScoreboard();
        Objective obj = board.registerNewObjective("onigokko", "dummy", "§6§l=== 鬼ごっこ ===");
        obj.setDisplaySlot(DisplaySlot.SIDEBAR);

        int totalRunners = players.size() - tracker.size(); // 全逃走者数
        int capturedCount = jailed.size();                  // 捕まった人数
        int aliveRunners = totalRunners - capturedCount;    // まだ逃げている人数
        int trackerCount = tracker.size();                  // 鬼の数

        String timeStr = "00:00";
        if (state == GameState.RUNNING && gameTask != null && !gameTask.isCancelled()) {
            timeStr = formatTime(currentTimeLeft);
        }

        int scoreLine = 15;
        obj.getScore("§7----------------").setScore(scoreLine--);
        obj.getScore("§f現在のモード:").setScore(scoreLine--);
        String modeText = "§7不明";
        if (state == GameState.WAITING) modeText = "§a待機中";
        else if (state == GameState.RUNNING) modeText = "§cゲーム中";
        else if (state == GameState.ENDING) modeText = "§e終了";
        obj.getScore(modeText).setScore(scoreLine--);
        obj.getScore("§1 ").setScore(scoreLine--);
        obj.getScore("§f残り時間:").setScore(scoreLine--);
        obj.getScore("§b" + timeStr).setScore(scoreLine--);
        obj.getScore("§2 ").setScore(scoreLine--);
        obj.getScore("§f逃走者: §a" + aliveRunners + "人 §7/ " + totalRunners).setScore(scoreLine--);
        obj.getScore("§f確保済: §c" + capturedCount + "人").setScore(scoreLine--);
        obj.getScore("§f鬼の数: §4" + trackerCount + "人").setScore(scoreLine--);
        if (tracker.contains(player.getUniqueId())) {
            obj.getScore("§3 ").setScore(scoreLine--);
            obj.getScore("§c[鬼データ]").setScore(scoreLine--);
            obj.getScore("§f現在の確保数: §e" + capturedCount).setScore(scoreLine--);
        }

        Team teamTracker = board.registerNewTeam("trackerTeam");
        teamTracker.setColor(ChatColor.RED);
        teamTracker.setPrefix("§c[追跡者] ");
        teamTracker.setOption(Team.Option.COLLISION_RULE, Team.OptionStatus.NEVER);

        Team teamRunner = board.registerNewTeam("runnerTeam");
        teamRunner.setColor(ChatColor.AQUA);
        teamRunner.setPrefix("§b[逃走者] ");
        teamRunner.setOption(Team.Option.COLLISION_RULE, Team.OptionStatus.NEVER);

        Team teamJailed = board.registerNewTeam("jailedTeam");
        teamJailed.setColor(ChatColor.GRAY);
        teamJailed.setPrefix("§7[逮捕] ");

        Objective pingObj = board.registerNewObjective("showPing", "dummy", "§7ms");
        pingObj.setDisplaySlot(DisplaySlot.BELOW_NAME);

        for (UUID uuid : players) {
            Player p= Bukkit.getPlayer(uuid);
            if (p == null) continue;
            String entryName = p.getName();
            if (jailed.contains(uuid)) {
                teamJailed.addEntry(entryName);
            } else if (tracker.contains(uuid)) {
                teamTracker.addEntry(entryName);
            } else {
                teamRunner.addEntry(entryName);
            }
            try {
                int ping = p.spigot().getPing();
                pingObj.getScore(entryName).setScore(ping);
            } catch (NoSuchMethodError e) {
                pingObj.getScore(entryName).setScore(0);
            }
        }
        player.setScoreboard(board);
    }

    private void sendGameActionBar() {
        for (UUID uuid : players) {
            Player p = Bukkit.getPlayer(uuid);
            if (p == null) continue;
            if (jailed.contains(uuid)) {
                p.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent("§7牢屋で待機中..."));
                continue;
            }
            boolean isTracker = tracker.contains(uuid);
            Set<UUID> targets = isTracker ? getActiveRunners() : tracker;
            Player nearestTarget = null;
            double minDistance = Double.MAX_VALUE;
            for (UUID targetId : targets) {
                Player target = Bukkit.getPlayer(targetId);
                if (target != null && target.getWorld() == p.getWorld()) {
                    double dist = p.getLocation().distance(target.getLocation());
                    if (dist < minDistance) {
                        minDistance = dist;
                        nearestTarget = target;
                    }
                }
            }
            String message;
            if (nearestTarget != null) {
                int distInt = (int) minDistance;
                String color = (distInt < 10) ? "§c§l" : (distInt < 30) ? "§e" : "§a";
                String targetRole = isTracker ? "逃走者" : "追跡者";
                message = "§f最短の" + targetRole + ": " + color + distInt + "m " + "§7(方向: " + getDirectionArrow(p, nearestTarget) + ")";
            } else {
                message = "§7近くにターゲットがいません";
            }

            p.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(message));
        }
    }

    public void stopGame(String reasonMessage) {
        state = GameState.ENDING;
        broadcast(reasonMessage);
        if (timerBar != null) {
            timerBar.removeAll();
            timerBar = null;
        }
        for (UUID uuid : players) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                updateScoreboard(player);
                player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_PLACE, 1, 1);
            }
        }
        players.clear();
        tracker.clear();
        jailed.clear();
        state = GameState.WAITING;
        broadcast("§7ゲームがリセットされました。再度'/onigokko entry'で参加してください。");
    }

    public void capturePlayer(Player oni, Player runner) {
        if (state != GameState.RUNNING) return;
        if (!tracker.contains(oni.getUniqueId())) return; // 鬼以外は捕まえられない
        if (jailed.contains(runner.getUniqueId())) return; // 既に捕まっている
        if (tracker.contains(runner.getUniqueId())) return; // 鬼同士は捕まらない
        jailed.add(runner.getUniqueId());
        runner.teleport(jailLocation);
        broadcast("&e" + runner.getName() + "が" + oni.getName() + "に捕まりました！");
        sendMessage(runner, "&c捕まってしまった！");
        for (UUID uuid : players) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) updateScoreboard(p);
        }
        // TODO: 全員捕まったかチェックなどのロジックをここに追加
    }

    public boolean isGameRunning() {
        return state == GameState.RUNNING;
    }

    private void broadcast(String message) {
        // TODO: prefixをconfigから
        Bukkit.broadcastMessage(ChatColor.translateAlternateColorCodes('&', "&3[鬼ごっこ] &r" + message));
    }

    private void sendMessage(Player player, String message) {
        player.sendMessage(ChatColor.translateAlternateColorCodes('&', message));
    }

    private String formatTime(int totalSeconds) {
        int minutes = totalSeconds / 60;
        int seconds = totalSeconds % 60;
        return String.format("%02d:%02d", minutes, seconds);
    }

    private Set<UUID> getActiveRunners() {
        Set<UUID> active = new HashSet<>(players);
        active.removeAll(tracker);
        active.removeAll(jailed);
        return active;
    }

    private String getDirectionArrow(Player p, Player target) {
        return "➔";
    }

    public void cleanup() {
        stopGame("プラグインのリロードにより終了");
        if (timerBar != null) {
            timerBar.removeAll();
            timerBar = null;
        }
    }
}