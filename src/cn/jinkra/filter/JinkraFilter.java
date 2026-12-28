package cn.jinkra.filter;

import com.google.common.io.ByteArrayDataOutput;
import com.google.common.io.ByteStreams;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** 聊天里的脏话打码后照发，再上公屏提示，短时间多次就踢出服务器；敏感词（涉政等）整条不发，只提示本人。 */
public final class JinkraFilter extends JavaPlugin implements Listener {
    private static final Pattern ONE = Pattern.compile("\\S+ +"), TWO = Pattern.compile("\\S+ +\\S+ +");
    private final Map<UUID, Deque<Long>> hits = new ConcurrentHashMap<>();
    private volatile Words insult, quiet;
    private volatile List<String> publicCommands, privateCommands, targetCommands;
    private volatile String star;
    private volatile int limit, seconds;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        load();
        getServer().getMessenger().registerOutgoingPluginChannel(this, "BungeeCord");
        getServer().getPluginManager().registerEvents(this, this);
    }

    private void load() {
        reloadConfig();
        var c = getConfig();
        insult = new Words(c.getStringList("insult"), c.getStringList("allow"));
        quiet = new Words(c.getStringList("quiet"), c.getStringList("allow"));
        publicCommands = c.getStringList("public-commands");
        privateCommands = c.getStringList("private-commands");
        targetCommands = c.getStringList("target-commands");
        star = c.getString("mask");
        limit = c.getInt("limit");
        seconds = c.getInt("seconds");
    }

    // 没登录的人说话会先被 AuthMe 取消（它更早），轮不到这里
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent e) {
        String s = check(e.getPlayer(), e.getMessage(), true);
        if (s == null) e.setCancelled(true); else e.setMessage(s);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        String m = e.getMessage(), name = m.substring(1).split(" ", 2)[0].toLowerCase(Locale.ROOT).replaceFirst("^.*:", "");
        boolean open = publicCommands.contains(name);
        if (!open && !privateCommands.contains(name)) return;
        Matcher head = (targetCommands.contains(name) ? TWO : ONE).matcher(m); // 对方的名字不能打码，不然发不到
        if (!head.lookingAt()) return;
        String text = m.substring(head.end()), s = check(e.getPlayer(), text, open);
        if (s == null) e.setCancelled(true); else if (!s.equals(text)) e.setMessage(head.group() + s);
    }

    /** 返回真正要发出去的话，null 表示不许发。open：别人都看得到的话才上公屏、计次数 */
    private String check(Player p, String message, boolean open) {
        String word = quiet.find(message);
        if (word != null) { // 敏感词最严重：哪儿都发不出去，也不上公屏，免得别人好奇
            p.sendMessage(text("quiet", p, 0));
            getLogger().info(p.getName() + " 发敏感词被拦：" + message);
            return null;
        }
        String masked = insult.mask(message, star);
        if (masked == null) return message;
        int n = open ? hit(p.getUniqueId()) : 0;
        getLogger().info(p.getName() + (open ? " 公屏第 " + n + " 次说脏话：" : " 私聊说脏话：") + message);
        if (n >= limit) hits.remove(p.getUniqueId());
        Bukkit.getScheduler().runTaskLater(this, () -> { // 等打过码的那句先显示出来，再提示
            if (!open) p.sendMessage(text("self", p, 0));
            else if (n < limit) everyone(text("notice", p, n));
            else { everyone(text("kicked", p, n)); kick(p, text("kick", p, n)); }
        }, 10);
        return masked;
    }

    /** 记一次，返回这段时间里一共几次 */
    private int hit(UUID id) {
        long now = System.currentTimeMillis();
        int[] n = new int[1];
        hits.compute(id, (k, q) -> {
            if (q == null) q = new ArrayDeque<>();
            while (!q.isEmpty() && now - q.peek() > seconds * 1000L) q.poll();
            q.add(now);
            n[0] = q.size();
            return q;
        });
        return n[0];
    }

    /** 在子服直接踢只会被代理送回大厅，所以让代理来踢；代理没理会再自己踢。 */
    private void kick(Player p, Component why) {
        ByteArrayDataOutput out = ByteStreams.newDataOutput();
        out.writeUTF("KickPlayerRaw");
        out.writeUTF(p.getName());
        out.writeUTF(GsonComponentSerializer.gson().serialize(why));
        p.sendPluginMessage(this, "BungeeCord", out.toByteArray());
        Bukkit.getScheduler().runTaskLater(this, () -> { if (p.isOnline()) p.kick(why); }, 20);
    }

    // 不用 Bukkit.broadcast：它只发给有 bukkit.broadcast.user 权限的人，装了 LuckPerms 时可能一个都收不到
    private static void everyone(Component c) {
        Bukkit.getOnlinePlayers().forEach(p -> p.sendMessage(c));
        Bukkit.getConsoleSender().sendMessage(c);
    }

    private Component text(String key, Player p, int n) {
        return MiniMessage.miniMessage().deserialize(getConfig().getString("messages." + key), Placeholder.unparsed("player", p.getName()),
            Placeholder.unparsed("count", String.valueOf(n)), Placeholder.unparsed("left", String.valueOf(limit - n)), Placeholder.unparsed("limit", String.valueOf(limit)));
    }

    @Override
    public boolean onCommand(CommandSender to, Command c, String label, String[] args) {
        if (args.length > 1 && args[0].equals("test")) { // 看一句话会不会被拦
            String s = String.join(" ", args).substring(5), w = insult.mask(s, star), q = quiet.find(s);
            to.sendMessage(q != null ? "敏感词，发不出去：" + q : w != null ? "脏话，会显示成：" + w : "不拦");
        } else { load(); to.sendMessage("屏蔽词已重新加载"); }
        return true;
    }
}
