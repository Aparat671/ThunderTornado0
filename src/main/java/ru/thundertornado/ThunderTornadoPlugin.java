package ru.thundertornado;

import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public final class ThunderTornadoPlugin extends JavaPlugin implements Listener {

    private static final String ITEM_NAME = "Грозовая молния";
    private static final double RADIUS = 20.0;
    private static final double DAMAGE = 25.0;
    private static final int EFFECT_TICKS = 20 * 6;
    private static final int TORNADO_TICKS = 60;
    private static final int COOLDOWN_MS = 10000;

    private final Map<UUID, Long> cooldowns = new HashMap<>();
    private NamespacedKey key;

    @Override
    public void onEnable() {
        key = new NamespacedKey(this, "thunder_tornado");
        getServer().getPluginManager().registerEvents(this, this);
        Objects.requireNonNull(getCommand("tornado")).setExecutor((sender, cmd, label, args) -> {
            if (sender instanceof Player p && p.hasPermission("thundertornado.give")) {
                p.getInventory().addItem(createItem());
                p.sendMessage(ChatColor.YELLOW + "Вы получили " + ITEM_NAME + "!");
                return true;
            }
            return false;
        });
        getLogger().info("ThunderTornado включён!");
    }

    private ItemStack createItem() {
        ItemStack item = new ItemStack(Material.LIGHTNING_ROD);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(ChatColor.YELLOW + ITEM_NAME);
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    private boolean isOurItem(ItemStack item) {
        if (item == null || item.getType() != Material.LIGHTNING_ROD) return false;
        ItemMeta meta = item.getItemMeta();
        return meta != null && meta.getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        Action a = e.getAction();
        if (a != Action.RIGHT_CLICK_AIR && a != Action.RIGHT_CLICK_BLOCK) return;

        ItemStack item = e.getItem();
        if (!isOurItem(item)) return;

        e.setCancelled(true);
        Player p = e.getPlayer();

        long now = System.currentTimeMillis();
        if (now - cooldowns.getOrDefault(p.getUniqueId(), 0L) < COOLDOWN_MS) return;

        Player target = null;
        double best = RADIUS;
        for (Player o : p.getWorld().getPlayers()) {
            if (o.equals(p) || o.isDead() || o.getGameMode() == GameMode.SPECTATOR) continue;
            double d = o.getLocation().distance(p.getLocation());
            if (d < best) { best = d; target = o; }
        }
        if (target == null) {
            p.sendMessage(ChatColor.GRAY + "Рядом нет противника — молния не сработала.");
            return;
        }

        cooldowns.put(p.getUniqueId(), now);
        item.setAmount(item.getAmount() - 1);
        p.getInventory().setItemInMainHand(item.getAmount() > 0 ? item : null);

        startTornado(p, target);
    }

    private void startTornado(Player caster, Player target) {
        target.sendMessage(ChatColor.YELLOW + "Гроза подхватывает тебя!");
        target.getWorld().playSound(target.getLocation(), Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 2f, 1f);
        target.getWorld().strikeLightningEffect(target.getLocation());

        new BukkitRunnable() {
            int ticks = 0;
            double angle = 0;
            @Override public void run() {
                if (!target.isOnline() || target.isDead()) {
                    cancel();
                    return;
                }
                angle += 0.45;
                Vector spin = new Vector(Math.cos(angle) * 0.35, 0.55, Math.sin(angle) * 0.35);
                target.setVelocity(spin);

                target.getWorld().spawnParticle(Particle.ELECTRIC_SPARK,
                        target.getLocation().add(0, 1, 0), 15, 0.4, 0.8, 0.4, 0.1);
                target.getWorld().spawnParticle(Particle.CLOUD,
                        target.getLocation(), 8, 0.3, 0.5, 0.3, 0.02);

                if (ticks % 10 == 0) {
                    target.getWorld().strikeLightningEffect(target.getLocation());
                }
                if (ticks % 20 == 0) {
                    target.getWorld().playSound(target.getLocation(),
                            Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 1f, 1.2f);
                }

                ticks++;
                if (ticks >= TORNADO_TICKS) {
                    cancel();
                    strike(caster, target);
                }
            }
        }.runTaskTimer(this, 1L, 1L);
    }

    private void strike(Player caster, Player target) {
        target.getWorld().strikeLightningEffect(target.getLocation());
        target.getWorld().playSound(target.getLocation(), Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 2f, 0.7f);

        target.damage(DAMAGE, caster);
        target.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, EFFECT_TICKS, 0, false, false, true));
        target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, EFFECT_TICKS, 9, false, false, true));
        target.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, EFFECT_TICKS, 0, false, false, true));
        target.sendActionBar(ChatColor.YELLOW + "⚡ Ты поражён грозой! ⚡");
    }
}
