package com.kiokouwhite.crossfight.util;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;

import java.io.File;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.time.Duration;

/**
 * /cf maj : met le plugin a jour d'un coup. Le dernier jar publie (dist/CrossfightUHC.jar du depot) est telecharge et
 * compare au jar en service (empreinte SHA-1) ; s'il differe, il est range dans plugins/update/ sous le nom du jar en
 * service : le serveur le met en place a son prochain demarrage. Avec « redemarrer », le serveur redemarre aussitot.
 * Le pack complet n'est pas en ligne (fichiers achetes) : il se pose toujours a la main.
 */
public final class Updater {

    private Updater() {}

    public static final String JAR_URL = "https://github.com/kiokouwhite/crossfight-uhc/raw/main/dist/CrossfightUHC.jar";
    /** Le dernier commit de la branche main (son identifiant seul), et le jar de ce commit. */
    private static final String COMMIT_URL = "https://api.github.com/repos/kiokouwhite/crossfight-uhc/commits/main";
    private static final String PINNED_URL = "https://raw.githubusercontent.com/kiokouwhite/crossfight-uhc/%s/dist/CrossfightUHC.jar";
    private static boolean running;

    public static void run(CommandSender sender, boolean restart) {
        if (running) { Msg.send(sender, "<yellow>Une mise a jour est deja en cours."); return; }
        running = true;
        CrossfightPlugin plugin = CrossfightPlugin.get();
        Msg.send(sender, "<gray>Telechargement du dernier jar...");
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            String result;
            boolean updated = false;
            try {
                File current = new File(plugin.getClass().getProtectionDomain().getCodeSource().getLocation().toURI());
                HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(15)).build();
                // L'adresse « main » passe par un cache de quelques minutes : juste apres une publication, elle sert encore
                // l'ancien jar. On demande donc d'abord a GitHub le dernier commit, puis le jar de ce commit precis.
                String url = JAR_URL;
                try {
                    HttpResponse<String> head = http.send(HttpRequest.newBuilder(URI.create(COMMIT_URL)).timeout(Duration.ofSeconds(20))
                            .header("Accept", "application/vnd.github.sha").header("User-Agent", "CrossfightUHC-Updater").GET().build(), HttpResponse.BodyHandlers.ofString());
                    String commit = head.body() == null ? "" : head.body().trim();
                    if (head.statusCode() == 200 && commit.matches("[0-9a-f]{40}")) url = String.format(PINNED_URL, commit);
                } catch (Exception ignored) { }
                HttpResponse<byte[]> res = http.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(120))
                        .header("Cache-Control", "no-cache").header("User-Agent", "CrossfightUHC-Updater").GET().build(), HttpResponse.BodyHandlers.ofByteArray());
                byte[] jar = res.body();
                // Un jar est une archive zip : elle commence par « PK ».
                if (res.statusCode() != 200 || jar.length < 100_000 || jar[0] != 'P' || jar[1] != 'K') {
                    result = "<red>Telechargement refuse (reponse " + res.statusCode() + ", " + jar.length + " octets). Rien n'est change.";
                } else if (sha1(jar).equals(sha1(Files.readAllBytes(current.toPath())))) {
                    result = "<green>Le plugin est deja a jour <gray>(" + sha1(jar).substring(0, 8) + ").";
                } else {
                    File folder = Bukkit.getUpdateFolderFile();
                    folder.mkdirs();
                    File target = new File(folder, current.getName());
                    Files.write(target.toPath(), jar);
                    updated = true;
                    result = "<green>Nouveau jar telecharge <gray>(" + sha1(jar).substring(0, 8) + ", " + jar.length / 1024 + " Ko)<green>. "
                            + (restart ? "Le serveur redemarre dans 5 secondes." : "Il sera en place au prochain redemarrage du serveur <gray>(/cf maj redemarrer le fait tout de suite).");
                }
            } catch (Exception ex) {
                result = "<red>Mise a jour impossible : " + ex.getClass().getSimpleName() + (ex.getMessage() == null ? "" : " (" + ex.getMessage() + ")") + ". Rien n'est change.";
            }
            final String message = result;
            final boolean go = updated && restart;
            Bukkit.getScheduler().runTask(plugin, () -> {
                running = false;
                Msg.send(sender, message);
                // Aussi dans la console, quand un joueur a lance la commande : on y lit ce qui s'est passe.
                if (sender != Bukkit.getConsoleSender()) Msg.send(Bukkit.getConsoleSender(), "<gray>/cf maj (" + sender.getName() + ") : " + message);
                if (!go) return;
                Msg.broadcast("<yellow>Le serveur redemarre dans 5 secondes pour une mise a jour.");
                // « restart » relance le serveur quand un script de redemarrage est regle (spigot.yml) ; sinon il s'arrete.
                Bukkit.getScheduler().runTaskLater(plugin, () -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "restart"), 100L);
            });
        });
    }

    private static String sha1(byte[] data) throws Exception {
        StringBuilder sb = new StringBuilder();
        for (byte b : MessageDigest.getInstance("SHA-1").digest(data)) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
