package net.azisaba.onigokko;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;

public class GameListener implements Listener {

    private final GameManager gameManager;

    public GameListener(GameManager gameManager) {
        this.gameManager = gameManager;
    }

    @EventHandler
    public void onPlayerInteract(PlayerInteractEntityEvent event) {
        if (!gameManager.isGameRunning()) return;
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getRightClicked() instanceof Player) {
            Player tracker = event.getPlayer();
            Player runner = (Player) event.getRightClicked();
            gameManager.capturePlayer(tracker, runner);
        }
    }
}
