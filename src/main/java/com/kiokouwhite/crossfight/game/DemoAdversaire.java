package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.util.Skins;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * /cf demo contre|falchion : un adversaire de demonstration, pour filmer une capacite. Un mannequin a l'apparence d'un
 * joueur (un skin de personnage tire au hasard, une epee en fer) se tient devant le joueur ; la meme commande le retire.
 * <ul>
 *   <li>contre : des que Marth lance son Contre, il le frappe dans la seconde du Contre (la riposte part), puis revient
 *   se placer devant lui pour la prise suivante ;</li>
 *   <li>falchion : immobile tant qu'on ne le frappe pas ; frappe-le et il te poursuit et te frappe, jusqu'a ce que tu
 *   n'aies plus que 5 coeurs (il s'arrete pile la) : de quoi filmer le soin de la Falchion. Frappe-le de nouveau pour
 *   qu'il reprenne.</li>
 *   <li>charisme : un allie, cette fois. Marth (son skin, sa Falchion, un faux pseudo) marche a cote du joueur, a sa
 *   droite, a son allure ; tant que le joueur est a 10 blocs de lui au plus, il a Vitesse, et la carte du Charisme de
 *   Marth (allie) a droite de l'ecran, comme en partie (Marth.Charisme).</li>
 *   <li>leader : Marth marche a cote du joueur comme pour charisme, ses coeurs sous son nom ; tant qu'il a plus de
 *   5 coeurs, son Esprit du Leader donne Force au joueur (et sa carte a droite). Un adversaire attend devant : frappe-le
 *   et il s'en prend a Marth, un coeur par coup, jusqu'a ce qu'il passe sous 5 coeurs ; la Force et la carte s'en vont
 *   des que Marth n'a plus que 5 coeurs. Frappe l'adversaire de nouveau : Marth retrouve ses 10 coeurs, et ca
 *   recommence.</li>
 * </ul>
 */
public final class DemoAdversaire implements Listener {

    public static final String TAG = "cf_demo_adversaire";
    public static final List<String> MODES = List.of("contre", "falchion", "charisme", "leader", "byleth", "ult", "bylethult2");

    private static final Map<UUID, Demo> DEMOS = new HashMap<>();
    private static final Random RND = new Random();
    /** Distance a laquelle il se tient devant le joueur (blocs), et sa vie (il ne doit jamais mourir). */
    private static final double DISTANCE = 2.4, VIE = 1000.0;
    /** Contre : le coup part ce nombre de ticks apres le debut du Contre (qui dure 20 ticks) ; le retour, apres la riposte. */
    private static final long COUP = 7L, RETOUR = 60L;
    /**
     * Falchion : un coup tous les CADENCE ticks, qui retire PERTE points de vie quelle que soit l'armure (un coeur : la
     * descente prend quelques secondes, avec ou sans armure) ; il s'arrete a PLANCHER points de vie (5 coeurs).
     */
    private static final int CADENCE = 12;
    private static final double PERTE = 2.0, PLANCHER = 10.0;
    /**
     * Charisme : sa place a cote du joueur (A_DROITE blocs a sa droite, EN_AVANT devant), sa plus grande allure (blocs
     * par tick : le joueur qui court avec Vitesse va a 0,4 environ), et la portee du Charisme (blocs).
     */
    private static final double A_DROITE = 1.6, EN_AVANT = 0.4, ALLURE_MAX = 0.6, PORTEE_CHARISME = 10.0, AVANCE = 4.0;
    /**
     * Leader : la vie de Marth (10 coeurs), le seuil de l'Esprit du Leader (Force tant qu'il a PLUS de 5 coeurs), ou
     * l'adversaire s'arrete (sous 5 coeurs : 4), et ce que lui retire chaque coup (un coeur), tous les CADENCE ticks.
     */
    private static final double VIE_MARTH = 20.0, SEUIL_LEADER = 10.0, PLANCHER_MARTH = 8.0, COUP_MARTH = 2.0;

    private static final class Demo {
        /** Le corps (remplace quand Byleth change de monde : un mannequin ne suit pas d'un monde a l'autre). */
        Mannequin corps;
        final String mode, perso, pseudo;
        /** Leader : Marth, l'allie que l'adversaire (le corps) vient frapper. */
        Mannequin allie;
        /** Le personnage de l'allie (sa tete devant son pseudo). */
        String persoAllie = "marth";
        boolean combat;
        int attente;
        /** Charisme : ou etait le joueur au tick d'avant (son pas, que Marth reprend pour rester a sa hauteur). */
        Location dernier;
        /** Ult : 0 dans le monde normal, 1 pendant la mise en scene, 2 dans les Tenebres ; les coups recus ; les retours. */
        int phase, coups;
        /** Ult : ses deux corps, celui du monde normal et celui des Tenebres (un mannequin ne change pas de monde). */
        Mannequin monde, tenebres;
        /** Ult : les zones gardees chargees (la ou Byleth doit apparaitre des l'arrivee). */
        final List<org.bukkit.Chunk> gardes = new ArrayList<>();
        Player joueur;
        Location retourJoueur, retourByleth;
        /** Bylethult2 : les trois adversaires dans les Tenebres, le personnage de leur skin, les coups recus, leur prochain coup. */
        final Map<Mannequin, String> ennemis = new java.util.LinkedHashMap<>();
        final Map<Mannequin, Integer> touches = new HashMap<>(), cadence = new HashMap<>();
        List<String> skins = List.of();
        int tues;
        BukkitTask tache;
        Demo(Mannequin corps, String mode, String perso, String pseudo) { this.corps = corps; this.mode = mode; this.perso = perso; this.pseudo = pseudo; }
        void retirer() {
            if (tache != null) tache.cancel();
            for (org.bukkit.Chunk c : gardes) c.removePluginChunkTicket(CrossfightPlugin.get());
            gardes.clear();
            // Ult : le joueur encore dans les Tenebres revient ou il etait.
            if (joueur != null && retourJoueur != null && joueur.isOnline() && !joueur.isDead()
                    && joueur.getWorld().equals(com.kiokouwhite.crossfight.character.fireemblem.Byleth.dimension())) joueur.teleport(retourJoueur);
            for (Mannequin e : ennemis.keySet()) if (e.isValid()) e.remove();
            if (corps != null && corps.isValid()) corps.remove();
            if (monde != null && monde.isValid()) monde.remove();
            if (tenebres != null && tenebres.isValid()) tenebres.remove();
            if (allie != null && allie.isValid()) allie.remove();
        }
    }

    /** Les adversaires de demonstration : l'uuid de leur corps (leur entree d'equipe), et le personnage de leur skin. */
    public static Map<String, String> tetes() {
        Map<String, String> out = new HashMap<>();
        for (Demo d : DEMOS.values()) {
            for (var e : d.ennemis.entrySet()) if (e.getKey().isValid() && e.getValue() != null) out.put(e.getKey().getUniqueId().toString(), e.getValue());
            if (d.corps != null && d.corps.isValid() && d.perso != null) out.put(d.corps.getUniqueId().toString(), d.perso);
            if (d.allie != null && d.allie.isValid()) out.put(d.allie.getUniqueId().toString(), d.persoAllie);
        }
        return out;
    }

    /**
     * Place l'adversaire de ce mode devant le joueur, ou le retire s'il y est deja (un adversaire d'un autre mode est
     * remplace). Vrai s'il vient d'etre place.
     */
    public static boolean toggle(Player p, String mode) {
        Demo old = DEMOS.remove(p.getUniqueId());
        if (old != null) {
            old.retirer();
            if (old.mode.equals(mode)) return false;
        }
        // Un skin de personnage au hasard (pas celui de Marth), de preference un qui a sa tete dans le pack (affichee devant
        // le pseudo, comme pour un joueur), et un faux pseudo.
        List<String> ids = new ArrayList<>(Skins.characters());
        ids.remove("marth");
        ids.remove("byleth");
        List<String> avecTete = new ArrayList<>(ids);
        avecTete.retainAll(com.kiokouwhite.crossfight.util.Heads.known());
        if (!avecTete.isEmpty()) ids = avecTete;
        // ... et dont le modele articule est dans le pack : ses coups d'epee se jouent avec lui (frappe()).
        List<String> avecModele = new ArrayList<>(ids);
        avecModele.removeIf(id -> !com.kiokouwhite.crossfight.util.Puppet.available(id));
        if (!avecModele.isEmpty()) ids = avecModele;
        if (mode.equals("bylethult2")) {
            // Le joueur (Byleth) part aussitot dans les Tenebres ; ses trois adversaires l'y rejoignent autour de lui.
            Demo d = new Demo(null, mode, null, "");
            java.util.Collections.shuffle(ids, RND);
            d.skins = new ArrayList<>(ids);
            d.joueur = p;
            d.retourJoueur = p.getLocation();
            org.bukkit.World dim = com.kiokouwhite.crossfight.character.fireemblem.Byleth.dimension();
            Location centre = com.kiokouwhite.crossfight.util.ArenaWorlds.center(dim);
            org.bukkit.Chunk c = centre.getChunk();
            c.addPluginChunkTicket(CrossfightPlugin.get());
            d.gardes.add(c);
            centre.setYaw(p.getLocation().getYaw());
            p.teleport(centre);
            p.playSound(p.getLocation(), org.bukkit.Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 0.5f);
            d.attente = 60;
            d.tache = Bukkit.getScheduler().runTaskTimer(CrossfightPlugin.get(), () -> tick(p, d), 1L, 1L);
            DEMOS.put(p.getUniqueId(), d);
            return true;
        }
        String perso = mode.equals("charisme") ? "marth" : mode.equals("ult") ? "byleth" : ids.isEmpty() ? null : ids.get(RND.nextInt(ids.size()));
        Demo d = new Demo(spawn(p, perso, mode.equals("charisme") ? cote(p) : place(p)), mode, perso, pseudo());
        if (mode.equals("charisme")) falchion(d.corps);
        if (mode.equals("leader")) {
            // Marth, a cote du joueur : 10 coeurs, sa Falchion, un faux pseudo, ses coeurs sous son nom.
            d.allie = spawn(p, "marth", cote(p));
            falchion(d.allie);
            var vie = d.allie.getAttribute(Attribute.MAX_HEALTH);
            if (vie != null) vie.setBaseValue(VIE_MARTH);
            d.allie.setHealth(VIE_MARTH);
            d.allie.customName(net.kyori.adventure.text.Component.text(pseudo()));
            d.allie.setCustomNameVisible(true);
            coeurs(d.allie);
        }
        if (mode.equals("byleth")) {
            // Byleth, alliee : devant le joueur, un peu a droite, face a l'adversaire, son Epee du Createur en main.
            // L'adversaire est a 5 blocs, un peu a gauche ; le joueur tombe a 3 coeurs, pour que le soin se voie.
            Vector devant = p.getLocation().getDirection().setY(0);
            if (devant.lengthSquared() < 1e-4) devant = new Vector(0, 0, 1);
            devant.normalize();
            Vector droite = new Vector(-devant.getZ(), 0, devant.getX());
            Location base = p.getLocation().clone();
            Location ennemi = base.clone().add(devant.clone().multiply(5.0)).add(droite.clone().multiply(-0.6));
            ennemi.setDirection(devant.clone().multiply(-1));
            d.corps.teleport(ennemi);
            d.corps.setImmovable(true);
            Location place = base.clone().add(devant.clone().multiply(3.6)).add(droite.clone().multiply(0.9));
            place.setDirection(ennemi.toVector().subtract(place.toVector()));
            d.allie = spawn(p, "byleth", place);
            d.persoAllie = "byleth";
            var byleth = CrossfightPlugin.get().characters().character("byleth");
            var eq = d.allie.getEquipment();
            if (byleth != null && eq != null) eq.setItemInMainHand(byleth.createWeapon());
            d.allie.customName(net.kyori.adventure.text.Component.text(pseudo()));
            d.allie.setCustomNameVisible(true);
            d.allie.setDescription(null);
            d.combat = true;
            d.attente = 30;
            if (p.getHealth() > BLESSE) p.setHealth(BLESSE);
        }
        if (mode.equals("ult")) {
            // Byleth, adverse : 10 coeurs sous son nom, son Epee du Createur ; l'ultime part deux secondes plus tard.
            equiperByleth(d.corps);
            d.monde = d.corps;
            d.joueur = p;
            d.attente = 40;
        }
        afficher(d);
        d.tache = Bukkit.getScheduler().runTaskTimer(CrossfightPlugin.get(), () -> tick(p, d), 1L, 1L);
        DEMOS.put(p.getUniqueId(), d);
        if (mode.equals("ult")) preparerTenebres(p, d, 0);
        return true;
    }

    /** Marth vient de lancer son Contre : l'adversaire « contre » de ce joueur, s'il en a un, le frappe aussitot. */
    public static void contre(Player p) {
        Demo d = DEMOS.get(p.getUniqueId());
        if (d == null || !d.mode.equals("contre")) return;
        Mannequin m = d.corps;
        if (!m.isValid() || !m.getWorld().equals(p.getWorld())) return;
        // Repousse par une riposte precedente, ou laisse loin : il revient d'abord devant le joueur.
        if (m.getLocation().distanceSquared(p.getLocation()) > 3.5 * 3.5) m.teleport(place(p));
        face(m, p);
        CrossfightPlugin plugin = CrossfightPlugin.get();
        // Un pas vers le joueur, puis le coup d'epee.
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!m.isValid() || !p.isOnline()) return;
            face(m, p);
            avance(m, p, 0.32);
            armer(d, p);
        }, 2L);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!m.isValid() || !p.isOnline() || !m.getWorld().equals(p.getWorld())) return;
            frappe(d, p, 4.0);
        }, COUP);
        // Apres la riposte (projection, puis 1 s immobilise), il revient se placer devant le joueur.
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!m.isValid() || !p.isOnline() || !m.getWorld().equals(p.getWorld())) return;
            m.setHealth(VIE);
            m.teleport(place(p));
        }, COUP + RETOUR);
    }

    /** Chaque tick : en falchion, il poursuit et frappe le joueur. */
    private static void tick(Player p, Demo d) {
        Mannequin m = d.corps;
        if (d.mode.equals("bylethult2")) { ult2(p, d); return; }
        if (!p.isOnline() || !m.isValid()) { d.retirer(); DEMOS.remove(p.getUniqueId(), d); return; }
        if (d.mode.equals("falchion")) combat(p, d);
        if (d.mode.equals("charisme")) {
            escorte(p, d, m);
            if (!p.isDead() && m.getLocation().distanceSquared(p.getLocation()) <= PORTEE_CHARISME * PORTEE_CHARISME) {
                com.kiokouwhite.crossfight.util.Effects.refresh(p, org.bukkit.potion.PotionEffectType.SPEED, 0, 45);
                com.kiokouwhite.crossfight.hud.InfluenceHud.threat(p, "marth_charisme", true, 45);
            }
        }
        if (d.mode.equals("leader")) leader(p, d);
        if (d.mode.equals("byleth")) byleth(p, d);
        if (d.mode.equals("ult")) ult(p, d);
    }

    /** Ult : la vie de Byleth (10 coeurs), ce que lui retire chaque coup (elle meurt au cinquieme), et ou le joueur arrive. */
    private static final double VIE_BYLETH = 20.0;
    private static final int COUPS_BYLETH = 5;
    private static final double ECART_TENEBRES = 6.0;

    /**
     * Ult, chaque tick : dans le monde normal, Byleth lance « Les Tenebres se consumeront elles-memes » a la fin de
     * l'attente (deux secondes apres la commande, puis des qu'on la frappe) ; dans les Tenebres, elle fait face au joueur.
     */
    private static void ult(Player p, Demo d) {
        Mannequin m = d.corps;
        if (d.phase != 2 || d.coups < COUPS_BYLETH) coeurs(m);
        if (d.phase != 2 && p.getTicksLived() % 20 == 0) balayer(d);
        if (d.phase == 2) { if (m.getWorld().equals(p.getWorld())) face(m, p); return; }
        if (d.phase != 0 || d.attente < 0) return;
        if (d.attente > 0) { d.attente--; return; }
        if (p.isDead() || !m.getWorld().equals(p.getWorld()) || d.tenebres == null || !d.tenebres.isValid()) return;
        d.phase = 1;
        d.attente = -1;
        face(m, p);
        m.setHealth(VIE_BYLETH);
        com.kiokouwhite.crossfight.util.Effects.root(m, 90);
        if (com.kiokouwhite.crossfight.util.Sounds.has("ability.byleth_ult")) com.kiokouwhite.crossfight.util.Sounds.at(m.getLocation().add(0, 1, 0), "ability.byleth_ult");
        List<org.bukkit.entity.LivingEntity> pris = new ArrayList<>();
        com.kiokouwhite.crossfight.character.fireemblem.Byleth.ultDemo(m, List.of(p), pris, () -> {
            if (DEMOS.get(p.getUniqueId()) != d || !p.isOnline() || p.isDead() || !pris.contains(p)) { d.phase = 0; return; }
            org.bukkit.World dim = com.kiokouwhite.crossfight.character.fireemblem.Byleth.dimension();
            d.retourJoueur = p.getLocation();
            d.retourByleth = m.getLocation();
            Location centre = com.kiokouwhite.crossfight.util.ArenaWorlds.center(dim);
            Location arrivee = centre.clone().add(ECART_TENEBRES, 0, 0);
            arrivee.setDirection(centre.toVector().subtract(arrivee.toVector()));
            centre.setDirection(arrivee.toVector().subtract(centre.toVector()));
            p.teleport(arrivee);
            d.corps = d.tenebres;
            balayer(d);
            d.corps.teleport(centre);
            d.corps.setHealth(VIE_BYLETH);
            montrer(d, d.corps, true);
            d.coups = 0;
            d.phase = 2;
            com.kiokouwhite.crossfight.util.Msg.send(p, "<dark_purple>Byleth t'a entraine dans les Tenebres. Tu n'en sortiras que par sa mort.");
            p.playSound(p.getLocation(), org.bukkit.Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 0.5f);
            dim.playSound(centre, org.bukkit.Sound.ENTITY_WITHER_SPAWN, 1f, 0.6f);
        }, () -> d.phase = 0);
    }

    /** Bylethult2 : trois adversaires a ECART_ENNEMIS blocs du joueur, morts en COUPS_ENNEMI coups ; leurs coups ne retirent presque rien. */
    private static final int NB_ENNEMIS = 3, COUPS_ENNEMI = 3;
    private static final double ECART_ENNEMIS = 6.0, VIE_ENNEMI = 20.0, EGRATIGNURE = 0.03;

    /**
     * Bylethult2, chaque tick : le joueur, dans les Tenebres, a les bonus de Byleth (Force, Vitesse, Resistance) ; ses
     * trois adversaires viennent le frapper sans presque rien lui retirer. Le dernier tue, il revient ou il etait.
     */
    private static void ult2(Player p, Demo d) {
        org.bukkit.World dim = com.kiokouwhite.crossfight.character.fireemblem.Byleth.dimension();
        if (!p.isOnline() || (d.tues < NB_ENNEMIS && !p.getWorld().equals(dim))) { d.retourJoueur = null; d.retirer(); DEMOS.remove(p.getUniqueId(), d); return; }
        if (d.tues >= NB_ENNEMIS) return;
        for (var fx : new org.bukkit.potion.PotionEffectType[]{org.bukkit.potion.PotionEffectType.STRENGTH, org.bukkit.potion.PotionEffectType.SPEED, org.bukkit.potion.PotionEffectType.RESISTANCE})
            com.kiokouwhite.crossfight.util.Effects.refresh(p, fx, 0, 45);
        // Les adversaires manquants (un monde vide met un moment a accepter une entite : on reessaie).
        if (d.ennemis.size() + d.tues < NB_ENNEMIS && p.getTicksLived() % 5 == 0) {
            int i = d.ennemis.size() + d.tues;
            double angle = Math.toRadians(p.getLocation().getYaw() + 90 + (i - 1) * 50);
            Location at = com.kiokouwhite.crossfight.util.ArenaWorlds.center(dim).add(Math.cos(angle) * ECART_ENNEMIS, 0, Math.sin(angle) * ECART_ENNEMIS);
            at.setDirection(p.getLocation().toVector().subtract(at.toVector()));
            String perso = d.skins.isEmpty() ? null : d.skins.get(i % d.skins.size());
            Mannequin e = spawn(p, perso, at);
            if (!e.isValid()) e.remove();
            else {
                var vie = e.getAttribute(Attribute.MAX_HEALTH);
                if (vie != null) vie.setBaseValue(VIE_ENNEMI);
                e.setHealth(VIE_ENNEMI);
                e.customName(net.kyori.adventure.text.Component.text(pseudo()));
                e.setCustomNameVisible(true);
                coeurs(e);
                d.ennemis.put(e, perso);
                d.touches.put(e, 0);
                d.cadence.put(e, 20 + 5 * i);
            }
        }
        if (p.getTicksLived() % 20 == 0) balayer(dim);
        if (d.attente > 0) { d.attente--; return; }
        if (p.isDead()) return;
        for (Mannequin e : d.ennemis.keySet()) {
            if (!e.isValid()) continue;
            face(e, p);
            double dist = e.getLocation().distance(p.getLocation());
            if (dist > 3.0) avance(e, p, 0.22);
            int attente = d.cadence.getOrDefault(e, 0);
            if (attente == 4 && dist <= 4.0) armer(e, d.ennemis.get(e), p);
            if (attente > 0) { d.cadence.put(e, attente - 1); continue; }
            if (dist > 3.6) continue;
            // Le coup (animation, son, recul) puis une egratignure, jamais sous un coeur.
            double avant = p.getHealth();
            coup(e, p, 0.01);
            if (!p.isDead()) p.setHealth(Math.max(Math.min(2.0, avant), avant - EGRATIGNURE));
            d.cadence.put(e, CADENCE * 2);
        }
    }

    /** Bylethult2 : un coup du joueur sur un adversaire ; au troisieme il meurt, et le dernier mort libere le joueur. */
    private static void coupUlt2(Player p, Demo d, Mannequin e) {
        int n = d.touches.merge(e, 1, Integer::sum);
        if (n < COUPS_ENNEMI) { e.setHealth(VIE_ENNEMI * (COUPS_ENNEMI - n) / COUPS_ENNEMI); coeurs(e); return; }
        org.bukkit.World dim = e.getWorld();
        Location at = e.getLocation().add(0, 1, 0);
        dim.playSound(at, org.bukkit.Sound.ENTITY_PLAYER_DEATH, 1f, 1f);
        dim.spawnParticle(org.bukkit.Particle.POOF, at, 30, 0.3, 0.6, 0.3, 0.02);
        d.ennemis.remove(e);
        d.touches.remove(e);
        e.remove();
        d.tues++;
        if (d.tues < NB_ENNEMIS) return;
        com.kiokouwhite.crossfight.util.Msg.send(p, "<dark_purple>Plus aucun ennemi n'est en vie dans les Tenebres : tu reviens a ta position de depart.");
        Bukkit.getScheduler().runTaskLater(CrossfightPlugin.get(), () -> {
            if (DEMOS.get(p.getUniqueId()) != d) return;
            DEMOS.remove(p.getUniqueId(), d);
            d.retirer();
            if (p.isOnline()) p.playSound(p.getLocation(), org.bukkit.Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 0.8f);
        }, 30L);
    }

    private static void equiperByleth(Mannequin m) {
        var byleth = CrossfightPlugin.get().characters().character("byleth");
        var eq = m.getEquipment();
        if (byleth != null && eq != null) eq.setItemInMainHand(byleth.createWeapon());
        var vie = m.getAttribute(Attribute.MAX_HEALTH);
        if (vie != null) vie.setBaseValue(VIE_BYLETH);
        m.setHealth(VIE_BYLETH);
    }

    /**
     * Ult : le corps de Byleth dans les Tenebres, pose d'avance (un monde vide met quelques secondes a accepter une
     * entite : on reessaie jusqu'a ce qu'il y soit). L'ultime ne part qu'une fois ce corps pret.
     */
    private static void preparerTenebres(Player p, Demo d, int essai) {
        if (DEMOS.get(p.getUniqueId()) != d) return;
        org.bukkit.World dim = com.kiokouwhite.crossfight.character.fireemblem.Byleth.dimension();
        Location centre = com.kiokouwhite.crossfight.util.ArenaWorlds.center(dim);
        if (d.gardes.isEmpty()) {
            // Les deux endroits ou Byleth se tient restent charges, meme quand le joueur est dans l'autre monde.
            for (org.bukkit.Chunk c : new org.bukkit.Chunk[]{centre.getChunk(), d.corps.getLocation().getChunk()}) {
                c.addPluginChunkTicket(CrossfightPlugin.get());
                d.gardes.add(c);
            }
        }
        Mannequin m = spawn(p, "byleth", centre);
        if (!m.isValid()) {
            m.remove();
            if (essai < 200) Bukkit.getScheduler().runTaskLater(CrossfightPlugin.get(), () -> preparerTenebres(p, d, essai + 1), 5L);
            return;
        }
        equiperByleth(m);
        m.setInvisible(true);
        // Elle ne recule pas sous les coups : les cinq coups s'enchainent sans avoir a la rattraper.
        m.setImmovable(true);
        d.tenebres = m;
        balayer(d);
    }

    /**
     * Ult : les corps des essais manques finissent parfois par apparaitre quand meme, au meme endroit ; on les retire
     * (ils prendraient les coups a la place de Byleth).
     */
    private static void balayer(Demo d) {
        if (d.tenebres == null || !d.tenebres.isValid()) return;
        balayer(d.tenebres.getWorld());
    }

    private static void balayer(org.bukkit.World monde) {
        java.util.Set<Mannequin> gardes = new java.util.HashSet<>();
        for (Demo x : DEMOS.values()) { gardes.add(x.corps); if (x.tenebres != null) gardes.add(x.tenebres); if (x.monde != null) gardes.add(x.monde); if (x.allie != null) gardes.add(x.allie); gardes.addAll(x.ennemis.keySet()); }
        for (Mannequin o : monde.getEntitiesByClass(Mannequin.class))
            if (o.getScoreboardTags().contains(TAG) && !gardes.contains(o)) o.remove();
    }

    /** Ult : ce corps (celui des Tenebres) se montre ou se cache, son nom et ses coeurs avec lui. */
    private static void montrer(Demo d, Mannequin m, boolean visible) {
        m.setInvisible(!visible);
        if (visible) { m.customName(net.kyori.adventure.text.Component.text(d.pseudo)); coeurs(m); }
        else m.setDescription(null);
        m.setCustomNameVisible(visible);
        var eq = m.getEquipment();
        var byleth = CrossfightPlugin.get().characters().character("byleth");
        if (eq != null) eq.setItemInMainHand(visible && byleth != null ? byleth.createWeapon() : null);
    }

    /** Ult : un coup du joueur sur Byleth. Dans les Tenebres, elle meurt au cinquieme ; dans le monde normal, elle relance l'ultime. */
    private static void coupUlt(Player p, Demo d) {
        Mannequin m = d.corps;
        if (d.phase == 0) { if (d.attente < 0) d.attente = 10; return; }
        if (d.phase != 2 || d.coups >= COUPS_BYLETH) return;
        d.coups++;
        m.setHealth(Math.max(1.0, VIE_BYLETH * (COUPS_BYLETH - d.coups) / COUPS_BYLETH));
        if (d.coups < COUPS_BYLETH) return;
        // Byleth meurt dans sa dimension : le joueur est libere, elle reapparait a sa place sans perdre de vie.
        org.bukkit.World dim = m.getWorld();
        dim.playSound(m.getLocation(), org.bukkit.Sound.ENTITY_PLAYER_DEATH, 1f, 0.8f);
        dim.playSound(m.getLocation(), org.bukkit.Sound.ENTITY_WITHER_DEATH, 0.6f, 1.2f);
        dim.spawnParticle(org.bukkit.Particle.REVERSE_PORTAL, m.getLocation().add(0, 1, 0), 120, 0.4, 0.8, 0.4, 0.3);
        dim.spawnParticle(org.bukkit.Particle.POOF, m.getLocation().add(0, 1, 0), 30, 0.3, 0.6, 0.3, 0.02);
        montrer(d, m, false);
        com.kiokouwhite.crossfight.util.Msg.send(p, "<dark_purple>Byleth est tombee dans les Tenebres : ses prisonniers sont liberes.");
        Bukkit.getScheduler().runTaskLater(CrossfightPlugin.get(), () -> {
            if (DEMOS.get(p.getUniqueId()) != d) return;
            if (p.isOnline() && d.retourJoueur != null) {
                p.teleport(d.retourJoueur);
                p.playSound(p.getLocation(), org.bukkit.Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 0.8f);
                com.kiokouwhite.crossfight.util.Msg.send(p, "<dark_purple>Tu es libere des Tenebres.");
            }
            d.corps = d.monde;
            d.corps.setHealth(VIE_BYLETH);
            d.retourJoueur = null;
            d.phase = 0;
            d.attente = -1;
        }, 20L);
    }

    /** Byleth : la vie du joueur au debut (3 coeurs), les degats de l'Epee du Createur, la part rendue aux allies, sa portee. */
    private static final double BLESSE = 6.0, COUP_BYLETH = 8.0, PART_ALLIE = 0.10, PORTEE_EMBLEME = 10.0;

    /**
     * Byleth, chaque tick : tant que le joueur n'a pas tous ses coeurs, elle frappe l'adversaire de son Epee du
     * Createur ; a chaque coup, son Embleme de Feu rend au joueur 10 % des degats (s'il est a 10 blocs d'elle ou
     * moins), avec la carte alliee du passif a droite de l'ecran. Tous ses coeurs revenus, elle s'arrete.
     */
    private static void byleth(Player p, Demo d) {
        Mannequin byleth = d.allie, ennemi = d.corps;
        if (byleth == null || !byleth.isValid()) { d.retirer(); DEMOS.remove(p.getUniqueId(), d); return; }
        if (!d.combat || p.isDead()) return;
        var max = p.getAttribute(Attribute.MAX_HEALTH);
        if (p.getHealth() >= (max == null ? 20 : max.getValue()) - 1e-6) { d.combat = false; return; }
        face(byleth, ennemi);
        face(ennemi, byleth);
        if (d.attente == 4) armer(byleth, "byleth", ennemi);
        if (d.attente > 0) { d.attente--; return; }
        frappe(byleth, ennemi, COUP_BYLETH);
        ennemi.setHealth(VIE);
        if (byleth.getWorld().equals(p.getWorld()) && byleth.getLocation().distanceSquared(p.getLocation()) <= PORTEE_EMBLEME * PORTEE_EMBLEME) {
            com.kiokouwhite.crossfight.util.Effects.heal(p, COUP_BYLETH * PART_ALLIE);
            com.kiokouwhite.crossfight.hud.InfluenceHud.threat(p, "byleth_embleme", true, 30);
            p.getWorld().spawnParticle(org.bukkit.Particle.HEART, p.getLocation().add(0, 2.1, 0), 1, 0.2, 0.1, 0.2, 0);
        }
        d.attente = CADENCE;
    }

    /** Marth tient sa Falchion (son modele 3D avec le pack prive). */
    private static void falchion(Mannequin m) {
        var marth = CrossfightPlugin.get().characters().character("marth");
        var eq = m.getEquipment();
        if (marth != null && eq != null) eq.setItemInMainHand(marth.createWeapon());
    }

    /** Les coeurs de Marth sous son nom : pleins en rouge, perdus en gris. */
    private static void coeurs(Mannequin m) {
        int pleins = (int) Math.ceil(m.getHealth() / 2.0);
        m.setDescription(net.kyori.adventure.text.Component.text("❤".repeat(Math.max(0, pleins)), net.kyori.adventure.text.format.NamedTextColor.RED)
                .append(net.kyori.adventure.text.Component.text("❤".repeat(Math.max(0, 10 - pleins)), net.kyori.adventure.text.format.NamedTextColor.DARK_GRAY)));
    }

    /**
     * Leader, chaque tick : Marth marche a cote du joueur ; tant qu'il a plus de 5 coeurs, Force et la carte de
     * l'Esprit du Leader pour le joueur (des qu'il n'en a plus que 5, elles s'en vont aussitot) ; en combat,
     * l'adversaire va jusqu'a Marth et le frappe, un coeur par coup, jusqu'a 4 coeurs.
     */
    private static void leader(Player p, Demo d) {
        Mannequin marth = d.allie, ennemi = d.corps;
        if (marth == null || !marth.isValid()) { d.retirer(); DEMOS.remove(p.getUniqueId(), d); return; }
        escorte(p, d, marth);
        boolean force = marth.getHealth() > SEUIL_LEADER && !p.isDead();
        if (force) {
            com.kiokouwhite.crossfight.util.Effects.refresh(p, org.bukkit.potion.PotionEffectType.STRENGTH, 0, 45);
            com.kiokouwhite.crossfight.hud.InfluenceHud.threat(p, "marth_leader", true, 45);
        } else if (d.combat || marth.getHealth() <= SEUIL_LEADER) {
            var fx = p.getPotionEffect(org.bukkit.potion.PotionEffectType.STRENGTH);
            if (fx != null && fx.getAmplifier() == 0 && !fx.hasParticles()) p.removePotionEffect(org.bukkit.potion.PotionEffectType.STRENGTH);
            com.kiokouwhite.crossfight.hud.InfluenceHud.threatEnd(p, "marth_leader");
        }
        if (!d.combat || !ennemi.getWorld().equals(marth.getWorld())) return;
        if (marth.getHealth() <= PLANCHER_MARTH) { d.combat = false; return; }
        face(ennemi, marth);
        double dist = ennemi.getLocation().distance(marth.getLocation());
        if (dist > 2.0) avance(ennemi, marth, 0.26);
        if (d.attente == 4 && dist <= 3.6) armer(d, marth);
        if (d.attente == 3 && dist <= 3.4) avance(ennemi, marth, 0.3);
        if (d.attente > 0) { d.attente--; return; }
        if (dist <= 3.0) {
            frappe(d, marth, 0.01);
            marth.setHealth(Math.max(PLANCHER_MARTH, Math.min(marth.getHealth(), VIE_MARTH) - COUP_MARTH));
            coeurs(marth);
            if (marth.getHealth() <= PLANCHER_MARTH) d.combat = false;
            d.attente = CADENCE;
        }
    }

    /**
     * Charisme : Marth reste a cote du joueur, a sa droite, et marche a son allure (il saute une marche, et revient d'un
     * coup s'il est trop loin ou dans un autre monde). Le joueur a moins de 10 blocs de lui a Vitesse et la carte du
     * Charisme, entretenues comme par le passif (elles tiennent un peu plus de 2 s quand il s'eloigne).
     */
    private static void escorte(Player p, Demo d, Mannequin m) {
        // Le pas du joueur (ce qu'il a parcouru depuis le tick d'avant) : Marth le reprend pour marcher a sa hauteur.
        Vector pas = d.dernier != null && d.dernier.getWorld() == p.getWorld()
                ? p.getLocation().toVector().subtract(d.dernier.toVector()).setY(0) : new Vector();
        d.dernier = p.getLocation().clone();
        if (pas.lengthSquared() > ALLURE_MAX * ALLURE_MAX) pas = new Vector();      // un saut de position (teleportation)
        // Sa place, la ou sera le joueur dans AVANCE ticks : chez celui qui regarde, la position d'une entite arrive et
        // s'affiche avec quelques ticks de retard sur la sienne ; sans cela, Marth semble le suivre au lieu de marcher a
        // cote de lui.
        Location but = cote(p).add(pas.clone().multiply(AVANCE));
        if (!m.getWorld().equals(p.getWorld())) { m.teleport(but); return; }
        Vector ecart = but.toVector().subtract(m.getLocation().toVector());
        double dy = ecart.getY();
        ecart.setY(0);
        double dist = ecart.length();
        if (dist > 8.0 || Math.abs(dy) > 4.0) { m.teleport(but); return; }
        // Le pas du joueur, plus de quoi rattraper l'ecart.
        Vector v = pas.clone().add(ecart.multiply(0.5));
        if (v.length() > ALLURE_MAX) v.normalize().multiply(ALLURE_MAX);
        if (v.lengthSquared() < 0.0004) v = new Vector();
        double vy = m.isOnGround() ? (dy > 0.5 && dist > 0.3 ? 0.42 : 0.0) : m.getVelocity().getY();
        m.setVelocity(v.setY(vy));
        // Il regarde ou il va, sinon dans la meme direction que le joueur.
        float yaw = p.getLocation().getYaw();
        if (dist > 0.4) { Location look = m.getLocation().clone(); look.setDirection(v.clone().setY(0)); yaw = look.getYaw(); }
        m.setRotation(yaw, 0f);
    }

    /** La place de Marth en escorte : a droite du joueur, un peu devant, a sa hauteur, tourne comme lui. */
    private static Location cote(Player p) {
        Vector dir = p.getLocation().getDirection().setY(0);
        if (dir.lengthSquared() < 1e-4) dir = new Vector(0, 0, 1);
        dir.normalize();
        Vector droite = new Vector(-dir.getZ(), 0, dir.getX());
        Location at = p.getLocation().clone().add(droite.multiply(A_DROITE)).add(dir.clone().multiply(EN_AVANT));
        at.setY(p.getLocation().getY());
        at.setYaw(p.getLocation().getYaw());
        at.setPitch(0f);
        return at;
    }

    /** Falchion : s'il est en combat, il poursuit le joueur et le frappe, jusqu'a 5 coeurs. */
    private static void combat(Player p, Demo d) {
        Mannequin m = d.corps;
        if (!d.combat) return;
        if (p.isDead() || !m.getWorld().equals(p.getWorld()) || p.getHealth() <= PLANCHER) { d.combat = false; return; }
        face(m, p);
        double dist = m.getLocation().distance(p.getLocation());
        if (dist > 2.0) avance(m, p, 0.22);
        if (d.attente == 4 && dist <= 3.6) armer(d, p);          // l'epee armee au-dessus de l'epaule...
        if (d.attente == 3 && dist <= 3.4) avance(m, p, 0.3);   // ... l'elan, juste avant le coup
        if (d.attente > 0) { d.attente--; return; }
        if (dist <= 3.0) {
            // Le coup (animation, son, recul) avec des degats infimes, puis la vraie perte, fixe : jamais sous 5 coeurs.
            double avant = p.getHealth();
            frappe(d, p, 0.01);
            if (!p.isDead()) p.setHealth(Math.max(PLANCHER, Math.min(p.getHealth(), avant - PERTE)));
            if (p.getHealth() <= PLANCHER) d.combat = false;
            d.attente = CADENCE;
        }
    }

    /** On frappe l'adversaire « falchion » : il entre en combat (si le joueur a plus de 5 coeurs). Il ne meurt jamais (pas plus que Marth en escorte). */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Mannequin m) || !m.getScoreboardTags().contains(TAG)) return;
        // Marth (leader) : seuls les coups de l'adversaire le touchent, et ses coeurs sont comptes par leader().
        for (Demo x : DEMOS.values()) {
            if (x.allie == m) {
                if (e.getDamager() != x.corps) e.setCancelled(true);
                return;
            }
        }
        for (Demo x : DEMOS.values()) {
            if (!x.ennemis.containsKey(m)) continue;
            // Bylethult2 : le coup ne retire rien de lui-meme, les coups sont comptes par coupUlt2().
            e.setDamage(0);
            if (com.kiokouwhite.crossfight.listener.DamageListener.livingAttackerOf(e.getDamager()) instanceof Player pu && DEMOS.get(pu.getUniqueId()) == x) coupUlt2(pu, x, m);
            return;
        }
        Demo d = null;
        for (Demo x : DEMOS.values()) if (x.corps == m) d = x;
        for (Demo x : DEMOS.values()) if (d == null && (x.monde == m || x.tenebres == m)) { e.setDamage(0); return; }
        if (d != null && d.mode.equals("ult")) {
            // Byleth : le coup ne lui retire rien de lui-meme, ses coeurs sont comptes par coupUlt().
            e.setDamage(0);
            if (com.kiokouwhite.crossfight.listener.DamageListener.livingAttackerOf(e.getDamager()) instanceof Player pu && DEMOS.get(pu.getUniqueId()) == d) coupUlt(pu, d);
            return;
        }
        Bukkit.getScheduler().runTask(CrossfightPlugin.get(), () -> { if (m.isValid()) m.setHealth(VIE); });
        if (d == null) return;
        if (!(com.kiokouwhite.crossfight.listener.DamageListener.livingAttackerOf(e.getDamager()) instanceof Player p)) return;
        if (DEMOS.get(p.getUniqueId()) != d) return;
        if (d.mode.equals("byleth")) {
            // Frappe : le joueur retombe a 3 coeurs et Byleth reprend ses coups.
            if (p.getHealth() > BLESSE) p.setHealth(BLESSE);
            if (!d.combat) { d.combat = true; d.attente = 10; }
            return;
        }
        if (d.mode.equals("leader")) {
            // Frappe : il s'en prend a Marth. Si Marth est deja sous 5 coeurs, il retrouve d'abord ses 10 coeurs.
            if (d.combat || d.allie == null || !d.allie.isValid()) return;
            if (d.allie.getHealth() <= SEUIL_LEADER) { d.allie.setHealth(VIE_MARTH); coeurs(d.allie); }
            d.combat = true;
            d.attente = 10;
            return;
        }
        if (!d.mode.equals("falchion") || d.combat || p.getHealth() <= PLANCHER) return;
        d.combat = true;
        d.attente = 6;
    }

    /**
     * Au-dessus de sa tete, exactement comme un joueur : son faux pseudo, en blanc, la tete du personnage de son skin
     * devant (posee par le tableau : ScoreboardManager), rien d'autre.
     */
    private static void afficher(Demo d) {
        if (d.corps == null || !d.corps.isValid()) return;
        d.corps.customName(net.kyori.adventure.text.Component.text(d.pseudo));
        d.corps.setCustomNameVisible(true);
        d.corps.setDescription(null);
    }

    /** Un faux pseudo de joueur, assemble au hasard. */
    private static String pseudo() {
        String[] debut = {"Shadow", "Neko", "Kuro", "Frost", "Pixel", "Zeph", "Raven", "Lumi", "Nova", "Blaze", "Yuki", "Drako", "Sora", "Mochi", "Vex"};
        String[] fin = {"_77", "Blade", "x", "_FR", "42", "Fox", "Senpai", "_", "11", "Kun", "Storm", "_Pvp", "99", "Wolf", "Ace"};
        return debut[RND.nextInt(debut.length)] + fin[RND.nextInt(fin.length)];
    }

    /** Retire tous les adversaires de demonstration (arret du plugin). */
    public static void removeAll() {
        for (Demo d : DEMOS.values()) d.retirer();
        DEMOS.clear();
    }

    /** /cf demo tutorat : un clic droit ouvre le menu de la lecon (character/fireemblem/Byleth). */
    @EventHandler
    public void onRightClick(org.bukkit.event.player.PlayerInteractEvent e) {
        if (e.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) return;
        if (e.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_AIR && e.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK) return;
        com.kiokouwhite.crossfight.character.fireemblem.Byleth.tutoratDemoClick(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        com.kiokouwhite.crossfight.character.fireemblem.Byleth.tutoratDemoQuit(e.getPlayer());
        Demo d = DEMOS.remove(e.getPlayer().getUniqueId());
        if (d != null) d.retirer();
    }

    /**
     * Il arme son coup : son modele articule (le meme que celui des animations de capacites) prend la place du
     * mannequin, l'epee levee au-dessus de l'epaule droite. Sans le modele dans le pack, rien (le bras balancera).
     */
    private static void armer(Demo d, org.bukkit.entity.LivingEntity p) { armer(d.corps, d.perso, p); }

    private static void armer(Mannequin m, String perso, org.bukkit.entity.LivingEntity p) {
        if (!m.isValid() || perso == null || !com.kiokouwhite.crossfight.util.Puppet.available(perso)) return;
        face(m, p);
        var eq = m.getEquipment();
        var pu = com.kiokouwhite.crossfight.util.Puppet.show(m, perso, eq == null ? null : eq.getItemInMainHand(), "debout");
        if (pu != null) { pu.pose("weiss_feu_arme", 3); pu.endAfter(14, 4); }
    }

    /**
     * Un coup d'epee qui se voit : le modele articule tranche en grande diagonale (sinon le bras du mannequin balance),
     * l'arc blanc du coup de taille entre les deux, le son d'un coup d'epee appuye, puis le coup lui-meme.
     */
    private static void frappe(Demo d, org.bukkit.entity.LivingEntity p, double degats) { frappe(d.corps, p, degats); }

    private static void frappe(Mannequin m, org.bukkit.entity.LivingEntity p, double degats) {
        coup(m, p, degats);
        m.setHealth(VIE);
    }

    /** Le coup d'epee seul, sans rendre sa vie au mannequin. */
    private static void coup(Mannequin m, org.bukkit.entity.LivingEntity p, double degats) {
        face(m, p);
        var pu = com.kiokouwhite.crossfight.util.Puppet.of(m);
        if (pu != null) { pu.pose("weiss_feu_tranche", 2); pu.endAfter(7, 4); }
        else m.swingMainHand();
        Vector vers = p.getLocation().toVector().subtract(m.getLocation().toVector()).setY(0);
        if (vers.lengthSquared() > 1e-4) vers.normalize(); else vers = m.getLocation().getDirection().setY(0);
        Location arc = m.getLocation().add(vers.clone().multiply(1.1)).add(0, 1.15, 0);
        m.getWorld().spawnParticle(org.bukkit.Particle.SWEEP_ATTACK, arc, 1, 0, 0, 0, 0);
        m.getWorld().spawnParticle(org.bukkit.Particle.CRIT, p.getLocation().add(0, 1.1, 0), 8, 0.25, 0.3, 0.25, 0.15);
        m.getWorld().playSound(m.getLocation(), org.bukkit.Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.0f, 1.0f);
        m.getWorld().playSound(m.getLocation(), org.bukkit.Sound.ENTITY_PLAYER_ATTACK_STRONG, 0.9f, 1.0f);
        p.setNoDamageTicks(0);
        p.damage(degats, m);
    }

    private static void avance(Mannequin m, org.bukkit.entity.LivingEntity p, double vitesse) {
        Vector vers = p.getLocation().toVector().subtract(m.getLocation().toVector()).setY(0);
        if (vers.lengthSquared() < 1e-4) return;
        Vector v = vers.normalize().multiply(vitesse);
        m.setVelocity(v.setY(m.isOnGround() ? 0.0 : m.getVelocity().getY()));
    }

    private static Mannequin spawn(Player p, String perso, Location at) {
        Mannequin m = (Mannequin) at.getWorld().spawnEntity(at, EntityType.MANNEQUIN);
        m.addScoreboardTag(TAG);
        m.setPersistent(false);
        m.setImmovable(false);
        // Le skin de ce personnage, sinon un skin par defaut du jeu. Son nom et sa vie : afficher().
        var profil = perso == null ? null : Skins.profile(perso);
        m.setProfile(profil != null ? profil : Mannequin.defaultProfile());
        var vie = m.getAttribute(Attribute.MAX_HEALTH);
        if (vie != null) vie.setBaseValue(VIE);
        m.setHealth(VIE);
        var eq = m.getEquipment();
        if (eq != null) eq.setItemInMainHand(new ItemStack(Material.IRON_SWORD));
        return m;
    }

    /** La place de l'adversaire : DISTANCE blocs devant le joueur, a sa hauteur, tourne vers lui. */
    private static Location place(Player p) {
        Vector dir = p.getLocation().getDirection().setY(0);
        if (dir.lengthSquared() < 1e-4) dir = new Vector(0, 0, 1);
        Location at = p.getLocation().clone().add(dir.normalize().multiply(DISTANCE));
        at.setY(p.getLocation().getY());
        at.setDirection(p.getLocation().toVector().subtract(at.toVector()));
        return at;
    }

    private static void face(Mannequin m, org.bukkit.entity.LivingEntity p) {
        Vector d = p.getEyeLocation().toVector().subtract(m.getEyeLocation().toVector());
        if (d.lengthSquared() < 1e-4) return;
        Location look = m.getLocation().clone();
        look.setDirection(d);
        m.setRotation(look.getYaw(), look.getPitch());
    }
}
