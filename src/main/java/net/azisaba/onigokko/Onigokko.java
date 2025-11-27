package net.azisaba.onigokko;

import org.bukkit.plugin.java.JavaPlugin;

public final class Onigokko extends JavaPlugin {

    private GameManager gameManager;

    @Override
    public void onEnable() {
        this.gameManager = new GameManager(this);
        this.getCommand("onigokko").setExecutor(new GameCommand(gameManager));
        this.getServer().getPluginManager().registerEvents(new GameListener(gameManager), this);
    }

    @Override
    public void onDisable() {
        if (gameManager != null) {
            gameManager.cleanup();
        }
    }
}
