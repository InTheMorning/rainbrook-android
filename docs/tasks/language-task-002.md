# Task language-002: The Draft French Text Of The App

- Status: open. Each text of the table waits for a glossary row or for the operator.
- Date: 2026-12-24
- Owning decision: musicindex ADR 0162 R-LANG-6 and R-LANG-8

`app/src/main/res/values-fr/strings.xml` has a French text for each name, because `LanguageTest` needs it.
220 texts use the words of `~/build/musicindex/docs/glossary.md` at `6289a45`. The table gives the other 46 texts.
The glossary has no row for the complete text, so the French is a proposal of this session.

Operator choice, 2026-12-24: "Track" is "Piste". "Titre" is only a title. "Song" stays "Morceau".

Operator choice, 2026-12-24: the app also has Quebec French, `fr-CA`. `app/src/main/res/values-fr-rCA/strings.xml` has
only the texts that differ. Android gets each other text from `values-fr`. The words that differ are:

| English | `fr` | `fr-CA` |
| --- | --- | --- |
| Playlist | Playlist | Liste de lecture |
| Podcast, podcaster | Podcast, podcasteur | Balado, baladodiffuseur |
| Scan | Scanner | Balayer |

In Settings, the rows **Bibliothèque** and **Boosts** show the values "Activé" and "Désactivé". The longer texts did
not fit on a screen of 360 x 780 dp. This choice of the orchestrator is open for the operator.

A visual check is open: a person who reads French examines each text, and examines that the labels fit on a small
phone.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| App labels | extend | `app/src/main/res/values/strings.xml` | It has the English names. `app_name` is now not translatable. |
| Language guard | reuse | `app/src/test/java/org/rainbrook/rainbrook/LanguageTest.kt` | It compares the names of each language. |

## Texts With No Glossary Row

| Name | English | French proposal |
| --- | --- | --- |
| `node_address_help` | The node gives the addresses of the index and the image cache. | Le nœud donne les adresses de l’index et du cache d’images. |
| `node_overrides_help` | Leave a field empty to use the address from the node. | Laissez un champ vide pour utiliser l’adresse donnée par le nœud. |
| `node_reset` | Reset to %1$s | Rétablir %1$s |
| `node_invalid_address_scheme` | The address is not valid: use the https or http scheme. | L’adresse n’est pas valide : elle doit commencer par https ou http. |
| `node_invalid_address_form` | The address is not valid: the base has an invalid form. | L’adresse n’est pas valide : sa forme est incorrecte. |
| `node_invalid_address_not_private` | The address is not valid: use a private IP address with http. | L’adresse n’est pas valide : avec http, utilisez une adresse IP privée. |
| `node_invalid_list` | The node gave a list that is not valid. | Le nœud a donné une liste qui n’est pas valide. |
| `node_connection` | Rainbrook cannot connect to the node. | Rainbrook ne peut pas se connecter au nœud. |
| `node_index_status` | The index answered with status %1$d. | L’index a répondu avec l’état %1$d. |
| `saved_filter_help` | Search and Live hide each result that this filter removes. Library shows each saved item. Use a minus sign before each term. Example: -host:wavlake.com hides the releases from wavlake.com. Clear the field to show all results. | Rechercher et Direct masquent chaque résultat que ce filtre retire. Bibliothèque affiche chaque élément enregistré. Mettez un signe moins devant chaque terme. Exemple : -host:wavlake.com masque les sorties de wavlake.com. Effacez le champ pour afficher tous les résultats. |
| `scope_count_more` | %1$s, %2$d or more results | %1$s, %2$d résultats ou plus |
| `scope_count` | %1$s, %2$d results | %1$s, %2$d résultats |
| `library_new_empty_text` | New releases and tracks from what you follow show here. | Les nouvelles sorties et les nouvelles pistes de ce que vous suivez s’affichent ici. |
| `library_shows_empty` | No shows yet. Add a show or an episode from Search. | Aucune émission pour le moment. Ajoutez une émission ou un épisode depuis Rechercher. |
| `library_episodes_empty` | No episodes yet. Add an episode from a show page. | Aucun épisode pour le moment. Ajoutez un épisode depuis la page d’une émission. |
| `more_named` | More, %1$s | Plus, %1$s |
| `library_matched_track` | track "%1$s" | piste « %1$s » |
| `names_failed` | Names from Music Index did not load. The next change of the text tries again. | Les noms de Music Index n’ont pas pu être chargés. La prochaine modification du texte relancera la demande. |
| `unplayable_queue_item` | Rainbrook has no audio that it can play for this item. | Rainbrook n’a pas d’audio qu’il peut lire pour cet élément. |
| `up_next_empty` | Play Next and Add to Queue put a track here. | Lire ensuite et Ajouter à la file d’attente placent une piste ici. |
| `queue_end_help` | What plays after the last track of the queue. | Ce qui est lu après la dernière piste de la file d’attente. |
| `no_events` | No events yet. | Aucun événement pour le moment. |
| `live_value_help` | Paste the live value address from the stream producer. Leave it empty to use the stream title only. | Collez l’adresse de la valeur en direct donnée par le producteur du flux audio. Laissez le champ vide pour utiliser seulement le titre du flux audio. |
| `download_what_you_add_help` | Downloads each release and track that you add to the Library. | Télécharge chaque sortie et chaque piste que vous ajoutez à la bibliothèque. |
| `wallet_scan_help` | Scan the connection QR code of your wallet. | Scannez le code QR de connexion de votre portefeuille. |
| `wallet_camera_access` | Allow camera access in Settings to scan a QR code. | Autorisez l’accès à l’appareil photo dans les paramètres du téléphone pour scanner un code QR. |
| `wallet_connect_scan_help` | Copy the connection text from your wallet, then tap Paste. Or scan its connection QR code. | Copiez le texte de connexion de votre portefeuille, puis touchez Coller. Vous pouvez aussi scanner son code QR de connexion. |
| `wallet_disconnect_question` | Disconnect the wallet? | Déconnecter le portefeuille ? |
| `wallet_connect_help` | Copy the connection text from your wallet, then tap Paste. | Copiez le texte de connexion de votre portefeuille, puis touchez Coller. |
| `wallet_connected_help` | The boost settings are on the Boosts screen. | Les réglages des boosts sont sur l’écran Boosts. |
| `boost_wallet_notice` | Boosts need a wallet. | Les boosts nécessitent un portefeuille. |
| `boost_amount_help` | Auto-boost pays your boost amount of %1$s, unless an override applies. | Le boost automatique paie le montant de votre boost, %1$s, sauf si une exception s’applique. |
| `boost_limit_help` | The daily limit stops auto-boost, not a manual boost. | La limite quotidienne arrête le boost automatique, mais pas un boost manuel. |
| `boost_blocks_help` | Turn on Stations and live items to use these. | Activez Stations et éléments en direct pour utiliser ces réglages. |
| `boost_override_save_error` | The override was not saved. Tap Save to try again. | L’exception n’a pas été enregistrée. Touchez Enregistrer pour réessayer. |
| `boost_override_menu` | Auto-boost: %1$s | Boost automatique : %1$s |
| `boost_history_empty` | No boosts yet. | Aucun boost pour le moment. |
| `boost_history_attempts` | %1$d attempts | %1$d tentatives |
| `settings_footer` | Each change applies at once. | Chaque modification s’applique immédiatement. |
| `chime_while_connecting_help` | Plays a sound until the stream starts. | Joue un son jusqu’au début du flux audio. |
| `about_footer` | Rainbrook is free software under the GNU AGPL 3.0. | Rainbrook est un logiciel libre sous licence GNU AGPL 3.0. |
| `boost_sheet_message_notice` | The artists and podcasters that receive this boost also receive the message. | Les artistes et les podcasteurs qui reçoivent ce boost reçoivent aussi le message. |
| `boost_no_track` | No boost. No V4V track plays. | Aucun boost. Aucune piste V4V n’est en cours de lecture. |
| `licenses_load_error` | The licenses could not load. Return to About. | Impossible de charger les licences. Revenez à À propos. |
| `shortcut_play` | Play Rainbrook | Lire Rainbrook |
| `shortcut_stop` | Stop Rainbrook | Arrêter Rainbrook |
