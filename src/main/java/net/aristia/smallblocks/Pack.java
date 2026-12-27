package net.aristia.smallblocks;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.UUID;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import net.kyori.adventure.text.Component;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/**
 * Offers players the resource pack with the pieces' pictures (made by pack/make-pack.py). Players download it from
 * this version's release, so the server never sends it itself. Saying no just leaves the borrowed pictures.
 */
final class Pack implements Listener {
    private static final UUID ID = UUID.nameUUIDFromBytes("smallblocks:pictures".getBytes(StandardCharsets.UTF_8));

    private final ResourcePackRequest request;

    Pack(SmallBlocks plugin) throws IOException {
        Properties pack = new Properties();
        try (InputStream in = plugin.getResource("pack.properties")) {
            pack.load(in);
        }
        request = ResourcePackRequest.resourcePackRequest()
            .packs(ResourcePackInfo.resourcePackInfo(ID, URI.create(pack.getProperty("url")), pack.getProperty("sha1")))
            .prompt(Component.text("Shows small blocks properly in your inventory"))
            .required(false)
            .replace(false)
            .build();
    }

    @EventHandler
    void onJoin(PlayerJoinEvent event) {
        event.getPlayer().sendResourcePacks(request);
    }
}
