# Coming soon : ce qui n'est pas dans la 1.0

La 1.0 sort avec moins de contenu, pour être plus facile à peaufiner. Le reste continue d'avancer, mais il est caché tant que la règle `coming-soon` est sur « non », sa valeur par défaut (`game.coming-soon`, dans `game/ComingSoon.java`). Sur « oui », tout revient : `/cf regle coming-soon oui`, ou l'échafaudage du menu des règles. Ce contenu arrive ensuite au fil des mises à jour, une par mois : le calendrier est dans la feuille de route (« 6. Après la 1.0 : une mise à jour par mois »).

- **Licences** : Earth Delta (Kishi, Kura, Taka, Hano) et Armed Blue Gunvolt (Gunvolt, Acura, Kirin, Asimov). Elles ne sont jamais tirées. Elles n'apparaissent ni dans le menu « Personnages et licences », ni dans le mode test, ni dans le résumé des réglages. `/cf change`, `/cf test duo`, `/cf test selection` et `/cf mannequin adversaire` les refusent.
- **Lieux** : Forest of Hope et le quartier général. Une nouvelle map ne les pose pas, et `/cf test <lieu>` les refuse. Un lieu déjà posé reste sur sa map ; `/cf structure liste` le signale.
- **Événements** : Match Found, Judgement, les doigts de Sukuna, la Transmission du One for All et la Flèche. Ils ne se déclenchent pas, et leurs réglages disparaissent du menu des règles. `/cf regle` les garde pour plus tard. `/cf sukuna`, `/cf ofa` et `/cf fleche` les refusent.
- **Pas encore dans le plugin**, seulement annoncés sur le site complet du guide (voir « Site du guide ») :
  - Jujutsu Kaisen (Yuji, Gojo, Sukuna, Toji) ;
  - RPG Maker (Mary, G., Madotsuki, The Batter) ;
  - Sieun, un personnage solitaire tiré du webtoon Héros Fragile ;
  - Kim Dokja, un personnage solitaire tiré du roman web Omniscient Reader's Viewpoint ;
  - la Forêt de la Mort, un événement ponctuel à la minute 20, en même temps que Regna Ferox, et l'Anthem, un événement aléatoire ;
  - My Hero Academia, Arc Sys (Ragna, Arakune, Sol, Bridget), JoJo's Bizarre Adventure et Naruto (Naruto, Sakura, Sasuke, Gaara) ;
  - les lieux du mois 11 : la Maison d'Hadès (Ancrage), Aperture Science, Megaton et Mercantîle (Échos) ;
  - neuf Échos : Anor Londo, Château de Bowser, Ranch Lon Lon, Hotland, Stardew Craft, Snowdin, Hallownest, Nation du Feu et Kaer Morhen.

Une commande refusée le dit (« coming soon, pas dans la 1.0 ») et rappelle `/cf regle coming-soon oui`. Le site public du guide ne montre pas ce contenu ; le site complet le marque d'un badge violet « Coming soon » (`COMING_SOON`, `COMING_SOON_LICENCES` et `PERSOS_SOON` dans `tools/build_site.py`). Le contenu des mises à jour qui n'était pas encore sur le site (l'Anthem, la Forêt de la Mort, My Hero Academia, Arc Sys, JoJo's Bizarre Adventure, Naruto, les quatre lieux du mois 11 et Kim Dokja) y porte le badge jaune « WIP » à la place (`APRES`, `APRES_LICENCES`, et `"apres"` pour un personnage seul, dans le même fichier) ; le site public ne le montre pas non plus. À côté de chaque badge « Coming soon » ou « WIP » de ce contenu, un numéro dit quelle mise à jour l'apporte (`MAJ`) : « Bonus » pour la Bonus Update, puis 1.1 pour le mois 1, jusqu'à 1.12. Ses licences et ses personnages ne comptent pas dans les chiffres du jeu : la 1.0 a 8 licences et 31 personnages.

Le badge jaune « WIP » reste sur ce qui est dans la 1.0 sans être fini :

- les mécaniques et événements : Niveaux d'armes, le Vœu de Naga, le Grand Terrassement, l'Ennui de Ryuk, la Triforce et Grima (événement aléatoire à concevoir, absent du plugin) ;
- les lieux : Beacon Academy, Mondstadt, Chromapolis, Laputa, Village Cocorico et Pueblo.
