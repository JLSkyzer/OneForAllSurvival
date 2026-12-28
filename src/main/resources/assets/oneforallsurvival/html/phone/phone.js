// Le téléphone du mod. Java appelle window.phone.render(view) à chaque état reçu du serveur ; la page répond par
// window.oneforall.send(...) (bridge.js). Contrat :
//   page -> Java : {"a":"ready"} ; {"a":"layout","rects":{"<id>":[x,y,w,h],...}} (px CSS, après chaque changement
//   d'écran, défilement ou redimensionnement) ; {"a":"unlock","code":"…"} ;
//   {"a":"setup","code":"…","wallpaper":"…"} (le fond choisi par l'assistant, envoyé avec le code) ; {"a":"lock"} ;
//   {"a":"changeCode","old":"…","new":"…"} ; {"a":"wallpaper","id":"…"} ; {"a":"airplane","on":true|false} ;
//   {"a":"erase","code":"…"} ; lot T2 : {"a":"insertSim","slot":N} (entier de 0 à 40) ; {"a":"removeSim"} ; {"a":"payPlan"} (règle les impayés de l'abonnement) ;
//   {"a":"requestSim","op":"<identifiant d'opérateur, 12 hexadécimaux>"} ; {"a":"antennaApp"} ; appli « Antenne »
//   (tâche 10) : {"a":"opTariff","value":N} (0 à 1 000 000) ; {"a":"opIssue"|"opRefuse"|"opSuspend"|"opReactivate"|
//   "opReplace"|"opDeactivate"|"opMain","id":"<uuid>"} (opDeactivate, tâche 15 : déjà confirmé par un second toucher
//   dans la page) ; {"a":"opAnonymous"} ; {"a":"opPage","n":N} (0 à 63) ; {"a":"opClose"}.
//   Java -> page : view = {session, lock: "SETUP"|"LOCKED"|"UNLOCKED", battery, serverMillis, zoneOffsetSeconds,
//   wallpaper, airplane, owner, ownerName, attemptsLeft, lockoutSeconds, last, net}, avec net = {sim, operator, bars,
//   number, holder, founderApp, founderAppAvailable, choices: [{slot, number, operator, validity}],
//   requestable: [{id, name, bars}], plan}. founderApp : l'icône « Antenne » se montre ; founderAppAvailable : le serveur
//   l'ouvrirait, sinon elle est grisée (classe off) et un toucher part quand même.
//   Verrouillé, net n'a ni number ni holder, ses listes sont vides et sim est grossier (ACTIVE s'y lit « présente ») :
//   la page montre ce qu'elle reçoit, sans rien deviner. Boîtes de layout du lot T2 : row-sim, sim-choice-<case>,
//   sim-remove, sim-request, request-<id>, app-antenna, status-bars (et sim-close, la fermeture de la feuille) ;
//   appli « Antenne » : op-close, op-tab-network, op-tab-cards, op-tab-tariff, op-tariff-field, op-tariff-save,
//   op-anonymous, op-issue-<id>, op-refuse-<id>, op-card-<id>, op-replace-<id>, op-deact-<id> (« Désactiver » : le
//   jeu ne garde une boîte que jusqu'à 48 caractères, un UUID en prend 36), op-main-<id>,
//   op-page-prev, op-page-next. Java -> page, appli : phone.antenna(vue | null), phone.antennaStatus(texte) (voir
//   plus bas) ; la vue porte aussi tariffText, nextTariffText (ou null) et capText, les montants écrits par le jeu
//   (revue de la tâche 10).
//   Lot T6 (abonnement) : net.plan = {regime: "BILLED"|"PREPAID"|"FOUNDER", tariff, tariffText, nextTariff (ou null),
//   nextTariffText (ou null), unpaid, unpaidText, suspended}, ou null (sans ligne, ou pour un autre que le
//   propriétaire) ; la vue de l'appli « Antenne » porte regime, unpaid et unpaidText par carte, puis unpaidTotal,
//   unpaidTotalText et taxPercent.
//   Lot T3, tâche 4b (appels) : page -> Java : {"a":"callDial","number":"<chiffres>"} ; {"a":"callAnswer"} ;
//   {"a":"callDecline"} ; {"a":"callHangup"} (sans numéro d'appel : Java prend celui du dernier état reçu) ;
//   {"a":"callMute"|"callSpeaker","on":true|false} ; {"a":"contactSave","number":"<chiffres>","name":"…"} ;
//   {"a":"contactRemove","number":"<chiffres>"} ; {"a":"phoneApp"} (demande le carnet). Champs exacts, rien d'autre
//   accepté ; numéro de 1 à 32 chiffres ASCII sans espace, nom de 1 à 32 caractères. Java -> page :
//   phone.call(état | null), état = {phase: "OUTGOING"|"INCOMING"|"ACTIVE"|"NONE", id, number, name, seconds (écoulées
//   depuis le décroché), muted, speaker, message (texte déjà traduit ou "")} ; un appel porté par un autre téléphone que
//   celui de l'écran arrive en NONE vide. phone.directory({contacts: [{number, name}], recents: [{number, name,
//   kind: "OUTGOING"|"INCOMING"|"MISSED", at (ms), seconds}]}), dans l'ordre du serveur. Boîtes de layout : app-phone,
//   tel-close, tel-tab-recents, tel-tab-contacts, tel-tab-keypad, contact-add, recent-<n>, contact-<n>,
//   contact-info-<n>, dial-0 à dial-9, dial-back, dial-call, dial-add, cform-cancel, cform-save, cform-name,
//   cform-number, cform-delete, call-answer, call-decline, call-hangup, call-mute, call-speaker, island.
//   Retours d'essai du 27/11 (clavier) : page -> Java : {"a":"textFocus","field":"none"|"text"|"digits"} quand un champ
//   de saisie prend ou perd la main ("digits" : inputmode numeric ; Java lui laisse alors sa saisie et y tape lui-même
//   les chiffres du pavé, et ceux de la rangée du haut dans un champ de chiffres, essai du 30/11 : Chromium prenait le
//   pavé pour Fin, Origine ou une flèche). Java -> page : phone.key(touche, répétée), touche "0" à
//   "9", "back" ou "enter", traduite par le jeu (PhoneKeys) et passée aux mêmes règles qu'une touche du navigateur :
//   dans MCEF, Chromium reçoit le code de touche de GLFW tel quel et ne reconnaît pas le pavé numérique ; le jeu ne lui
//   donne plus ces touches hors d'un champ.
//   Retours d'essai du 27/11 (Face ID) : page -> Java : {"a":"faceId","on":true,"code":"…"} (activer, code demandé) ;
//   {"a":"faceId","on":false} (couper). Java -> page : view.faceId (Face ID actif : vue déverrouillée du propriétaire) ;
//   view.last : FACE_UNLOCKED (à l'ouverture : déverrouillé par le visage, la page joue l'animation sur l'écran
//   verrouillé puis passe à l'accueil), FACE_NOT_RECOGNIZED (à l'ouverture : visage couvert, le pavé avec « Visage non
//   reconnu »), FACE_ID_ON, FACE_ID_OFF. Boîte de layout : row-faceid.
//   « Partager mon numéro » (même jour) : page -> Java : {"a":"shareScan"} (la liste) ; {"a":"shareSend","to":N} (N : le
//   numéro d'entité d'une ligne reçue). Java -> page : phone.share({rows: [{id, name}], message}) : les personnes à
//   proximité telles que le serveur les liste (les plus proches d'abord) et le mot du dernier envoi (texte traduit ou
//   ""). Boîtes de layout : contact-share, share-close, share-<id>.
//   Lot T3, tâche 10 (Messages) : page -> Java : {"a":"msgList"} (la liste) ; {"a":"msgOpen"|"msgDelete"|"msgTyping",
//   "number":"<10 chiffres>"} (ouvrir marque lu) ; {"a":"msgSend","number":"…","text":"…"} (1 à 280 caractères) ;
//   {"a":"msgResend","number":"…","id":"<uuid du message non distribué>"}. Java -> page : phone.messages(objet) avec
//   objet.kind : "LIST" {chats: [{number, name, preview, at, out, undelivered, unread}]}, "THREAD" {number, name, lines:
//   [{id, out, text, at, undelivered}]}, "OUTCOME" {number, outcome: "DELIVERED"|"UNDELIVERED"|"BAD_NUMBER"|"SELF"|
//   "EMPTY"|"TOO_FAST"|"FULL", message (texte du serveur, déjà traduit)}, "TYPING" {number, name}. Boîtes de layout :
//   app-messages, msg-close, msg-add, msg-chat-<n>, mt-back, mt-delete, mt-input, mt-send, mt-resend-<n>, nform-cancel,
//   nform-ok, nform-number, nform-contact-<n>. Champ de saisie : textFocus "text" (le fil), "digits" (le numéro).
//   Lot T4, tâche 6 (Photos, Appareil photo) : page -> Java : {"a":"photoList"} (la galerie) ; {"a":"photoWant","ids":["<uuid>",…]} (les vignettes visibles,
//   24 au plus) ; {"a":"photoDelete","id":"<uuid>"} ; {"a":"cameraOpen"} (l'écran se ferme, le viseur du jeu s'ouvre). Java -> page : phone.photos(objet) avec
//   objet.kind : "GALLERY" {photos: [{id, at, selfie}]}, "IMAGE" {id, src: data:image/jpeg;base64,…}, "MISSING" {id}, "REMOVED" {id}. Boîtes de
//   layout : app-photos, app-camera, ph-close, ph-cell-<n> (les vignettes visibles), pv-back, pv-delete, pv-share.
//   Lot T4, tâche 7 (partage dans Messages) : page -> Java : {"a":"msgSendPhoto","number":"<10 chiffres>","id":"<uuid d'une photo de la
//   galerie>"} (avec, au choix, "text" : une légende) ; {"a":"photoSave","id":"<uuid>"} (enregistrer dans sa galerie une photo reçue).
//   Java -> page : les lignes d'un fil portent photo ("<uuid>" ou "") et photoGone (retirée par l'équipe), un chat photo (le dernier
//   message est une photo), l'issue "NO_PHOTO", et phone.photos({kind: "OUTCOME", outcome}) (« PLAYER_FULL » : galerie pleine).
//   Boîtes de layout de plus : mt-save-<n>.
//   Lot T5, tâche 10 (Écho) : une publication est désignée par son numéro k de cet écran, jamais par un identifiant. Page -> Java :
//   {"a":"echoPage","feed":"ALL"|"MENTIONS"|"MINE","before":0|k} ; {"a":"echoPost","text":"…","photo":""|"<uuid d'une photo de la
//   galerie>","official":bool} ; {"a":"echoLike","post":k,"on":bool} ; {"a":"echoDelete","post":k} ; {"a":"echoThumbs","posts":[k,…]}
//   (les vignettes qu'on voit, 20 au plus) ; {"a":"echoFull","post":k} (l'image entière ; 0 : la visionneuse est fermée). Java -> page :
//   phone.echo(objet) avec objet.kind : "PAGE" {feed, before, issue, mayOfficial, unread, maxText, posts: [{k, name, verified, text,
//   photo, thumb, at, likes, liked, mine}]}, "OUTCOME" {action, issue, post, view: [publication]}, "REMOVED" {post}, "PHOTO_REMOVED"
//   {post}, "BADGE" {unread}, "THUMB" / "IMAGE" {post, src: data:image/jpeg;base64,…}, "THUMB_MISSING" / "IMAGE_MISSING" {post}. La vue
//   porte echoUnread (pastille de l'icône). Boîtes de layout : app-echo, ec-close, ec-refresh, ec-new, ec-tab-all, ec-tab-mentions,
//   ec-tab-mine, ec-more, ec-like-<k>, ec-del-<k>, ec-photo-<k>, ec-cancel, ec-send, ec-input, ec-pick, ec-unpick, ec-official,
//   ec-pick-cancel, ec-pick-<n>, ec-vback, pv-echo. Champ de saisie : textFocus "text".
//   Lot T5, tâche 12 (App Store et ses applis) : une annonce et une note sont désignées par un numéro k de cet écran.
//   Page -> Java : {"a":"storeCatalogue"} ; {"a":"storeBuy","app":"notes","price":p} (le prix affiché, en cuivres) ;
//   {"a":"storeRemove","app":"…"}. Java -> page : phone.store(objet) avec objet.kind : "CATALOGUE" {issue, apps:
//   [{app, price, priceText, installed, owned}]}, "OUTCOME" {action, issue, app, item}. La vue porte apps (les applis
//   installées, déverrouillé seulement). Boîtes de layout : app-store, app-ads, app-map, app-notes, store-close,
//   store-get-<appli>, store-open-<appli>, store-del-<appli>.
//   Notes : page -> Java : {"a":"notesList"} ; {"a":"noteOpen"|"noteDelete","note":k} ; {"a":"noteSave","note":0|k,
//   "part":i,"parts":n,"text":"morceau"} (0 : une nouvelle). Java -> page : "NOTES" {issue, notes: [{k, excerpt, length,
//   at}], maxText, max}, "NOTE" {issue, k, text, at, maxText}. Boîtes : nt-close, nt-add, nt-row-<k>, nt-back, nt-save,
//   nt-input, nt-delete. Le brouillon reste chez le client (le serveur n'en voit rien) : page -> Java : {"a":"noteDraft",
//   "note":0|k,"part":i,"parts":n,"text":"morceau"} à chaque changement ; {"a":"noteDraftDrop"} quand il n'y en a plus.
//   Java -> page : "NOTE_DRAFT" {k, original, text, maxText}, une fois, à une page neuve du même téléphone.
//   Annonces : page -> Java : {"a":"adsList","mine":bool,"before":0|k} ; {"a":"adsPost","title","text","price",
//   "number":bool} ; {"a":"adsDelete"|"adsContact","ad":k}. Java -> page : "ADS" {issue, mine, before, ads: [{k, author,
//   title, text, price, hasNumber, at, mine}], perPlayer, keepDays}, "CONTACT" {issue, ad, number}. Boîtes : ad-close,
//   ad-add, ad-tab-all, ad-tab-mine, ad-contact-<k>, ad-del-<k>, ad-more, ad-cancel, ad-post, ad-title, ad-price,
//   ad-text, ad-number.
//   Carte : page -> Java : {"a":"mapView"}. Java -> page : "MAP" {issue, network, range, x, z, total, elsewhere,
//   antennas: [{operator, x, z, state: "UNKNOWN"|"UP"|"DOWN"}]} (dimension du joueur, les plus proches d'abord).
//   Boîtes : mp-close, mp-refresh, mp-plot.
//   Lot T5, tâche 11 (Ombre) : un canal est désigné par son nom, un message par son numéro m de cet écran. Page -> Java :
//   {"a":"shadowHome"} ; {"a":"shadowPseudo","pseudo":"…"} ; {"a":"shadowJoin","channel":"…"} ; {"a":"shadowLeave","channel":"…"} ;
//   {"a":"shadowOpen","channel":"…","before":0|m} ; {"a":"shadowSend","channel":"…","text":"…"}. Java -> page : phone.shadow(objet) avec
//   objet.kind : "HOME" {issue, pseudo, channels: [{name, key, fresh}], maxText, keepHours}, "CHANNEL" {issue, name, key, before,
//   messages: [{m, pseudo, text, at, mine}], maxText, keepHours}, "OUTCOME" {action, issue, name, key}, "NEW" {key}, "REMOVED"
//   {key, m}, "CLOSED" {key}. La vue porte shadowNew (pastille de l'icône, sans son ni bandeau). Boîtes de layout : app-shadow,
//   om-close, om-back, om-leave, om-pseudo, om-pseudo-ok, om-channel, om-join, om-row-<n>, om-input, om-send, om-more. Champ de
//   saisie : textFocus "text".
// Le serveur fait foi : la page ne juge aucun code, elle les transmet. Tout texte venu de la vue passe par textContent.
// Un téléphone neuf (lock SETUP) montre l'assistant de première configuration : Bonjour, Configuration rapide, Fond
// d'écran, le code (écran #lock), puis Tout est prêt. Rien n'est configuré avant l'envoi du code : fermer avant laisse
// un téléphone neuf, et la prochaine ouverture reprend l'assistant au début.
// Avec une adresse qui finit par #mock, une fausse vue et un faux serveur tiennent lieu du jeu : un téléphone neuf
// (l'assistant), ou déjà codé (1234) après phoneMock.locked().
(function () {
  'use strict';

  var CODE_LENGTH = 4;
  var WALLPAPERS = ['aube', 'lagon', 'jungle', 'nuit'];
  var LOCKS = ['SETUP', 'LOCKED', 'UNLOCKED'];
  var SIMS = ['NONE', 'UNKNOWN', 'ACTIVE', 'SUSPENDED', 'DEACTIVATED'];
  // Les textes d'état de la carte et du réseau : mêmes noms que PhoneStatusText.Shown et mêmes textes que fr_fr.json
  // (garde : PhoneStatusTextTest, qui relit cette table). OPERATOR (le nom de l'opérateur) et NUMBER (le numéro) viennent
  // de la vue.
  var STATUS_TEXTS = {
    NO_SIM: 'Pas de SIM',
    UNRECOGNIZED: 'SIM inconnue',
    SUSPENDED: 'SIM suspendue',
    INACTIVE: 'SIM inactive',
    NO_SERVICE: 'Pas de service',
    AIRPLANE: 'Mode avion',
    NO_CARD: 'Aucune carte SIM'
  };
  // La durée restante d'un blocage : en secondes jusqu'à WAIT_MINUTES_FROM - 1, puis en minutes (et secondes). Même
  // règle que PhoneWaitText et mêmes textes que fr_fr.json (garde : PhoneWaitTextTest, qui relit ces lignes).
  var WAIT_MINUTES_FROM = 120;
  var WAIT_TEXTS = {
    SECONDS: '{s} s',
    MINUTES: '{m} min',
    MINUTES_SECONDS: '{m} min {s} s'
  };
  var SLOTS = 41; // les cases d'un inventaire de joueur (0 à 40)
  var REQUESTABLE = 16;
  var OPERATOR_ID = /^[0-9a-f]{12}$/;
  // Ce que vaut une carte de l'inventaire (validity), tel que la feuille l'écrit.
  var VALIDITY_TEXT = { ACTIVE: 'Active', SUSPENDED: 'Suspendue', DEACTIVATED: 'Désactivée', UNKNOWN: 'Non reconnue' };
  // L'issue d'un geste de carte (last) : un bandeau bref pour une réussite, une alerte pour un refus. Mêmes textes que
  // fr_fr.json (screen.oneforallsurvival.phone.*), figés à la tâche 7.
  var SIM_TOASTS = {
    SIM_INSERTED: 'Carte SIM insérée.',
    SIM_REMOVED: 'Carte SIM retirée.',
    SIM_REQUESTED: "Demande envoyée à l'opérateur.",
    PLAN_PAID: 'Impayé réglé.'
  };
  var SIM_ALERTS = {
    SIM_UNKNOWN: ['Carte SIM', 'Carte SIM non valable.'],
    INVENTORY_FULL: ['Carte SIM', 'Inventaire plein : carte gardée.'],
    ALREADY_REQUESTED: ['Demande de carte', 'Déjà demandée à cet opérateur.'],
    REQUESTS_FULL: ['Demande de carte', 'File pleine : réessayez plus tard.'],
    NO_NETWORK: ['Réseau', 'Pas de réseau.'],
    PLAN_CANNOT_PAY: ['Abonnement', 'Pas assez de pièces sur vous pour régler l\'impayé.']
  };
  var DAYS = ['dimanche', 'lundi', 'mardi', 'mercredi', 'jeudi', 'vendredi', 'samedi'];
  var MONTHS = ['janvier', 'février', 'mars', 'avril', 'mai', 'juin', 'juillet', 'août', 'septembre', 'octobre',
    'novembre', 'décembre'];
  var PENDING_MS = 2500; // le serveur ne répond pas à un geste trop rapproché : la page n'attend pas sans fin
  var LAYOUT_DELAY_MS = 720; // après la fin des animations d'écran (0,63 s au plus)
  var PLAN_REGIMES = ['BILLED', 'PREPAID', 'FOUNDER']; // PhoneBillingRules.Regime
  // Les étapes de l'assistant, dans l'ordre ; 'code' est l'écran #lock, 'ready' l'écran « Tout est prêt ».
  // Point d'extension : le lot T2 (réseau, carte SIM) ajoutera une étape 'sim' entre 'code' et 'ready'. L'ajouter
  // à cette liste ne suffit pas : render() envoie à l'écran 'ready' dès que la vue passe de SETUP à UNLOCKED (il
  // faudra viser 'sim'), goWizard() refuse 'ready' et non 'sim', wizardStep() ne connaît que 'setup' et 'ready',
  // et collectRects(), wizardTap() et index.html (un .wz-step data-step="sim") devront connaître l'étape.
  var WIZARD = ['hello', 'quick', 'wallpaper', 'code', 'ready'];
  var HELLO = ['Bonjour', 'Hello', 'Hola', 'Ciao', 'Hallo', 'Olá', 'Hej', 'Bonjour'];
  var HELLO_SHOW_MS = 1500; // un mot reste lisible ; le fondu dure 0,45 s (phone.css)
  var HELLO_FADE_MS = 450;

  var mockMode = String(window.location.href).slice(-5) === '#mock';

  function $(id) { return document.getElementById(id); }

  var phoneEl = $('phone');

  // ------------------------------------------------------------------------------------------- État de la page

  var state = {
    view: null,
    session: null,
    screen: 'lock', // setup | ready | lock | home | settings
    wizard: 'hello', // étape de l'assistant pendant l'écran setup (voir WIZARD)
    setupWallpaper: 'aube', // fond choisi dans l'assistant, envoyé avec le code
    helloTimer: null,
    helloIndex: 0,
    clockBase: 0, // heure locale du serveur (ms) à la réception
    clockAt: 0, // performance.now() à la réception
    lockoutEnd: 0, // performance.now() de fin du blocage, 0 sans blocage
    showAttempts: false,
    pending: null, // geste envoyé, en attente de réponse : { kind, timer }
    setupFirst: null, // première saisie du choix du code
    sheet: null, // { mode: 'change'|'erase', step, old, fresh }
    simOpen: false, // feuille « Carte SIM » ouverte (Réglages)
    requestsOpen: false, // liste « Demander une carte » dépliée
    faceMsg: false, // « Visage non reconnu » sous le pavé, jusqu'au premier chiffre
    alertActions: [null, null]
  };

  function send(message) {
    if (window.oneforall) {
      window.oneforall.send(message);
    }
  }

  // ------------------------------------------------------------------------------------------- Lecture de la vue

  function finite(x) {
    return typeof x === 'number' && isFinite(x);
  }

  function num(x, min, max, fallback) {
    var n = typeof x === 'number' && isFinite(x) ? Math.floor(x) : fallback;
    return Math.max(min, Math.min(max, n));
  }

  function text(x, max) {
    return typeof x === 'string' ? x.slice(0, max) : '';
  }

  function integer(x, min, max) {
    return typeof x === 'number' && isFinite(x) && Math.floor(x) === x && x >= min && x <= max;
  }

  /** La vue réseau, bornée comme le serveur la borne ; verrouillé, rien d'autre que la carte, l'opérateur, les barres. */
  function cleanNet(n, unlocked) {
    n = n && typeof n === 'object' ? n : {};
    var out = {
      sim: SIMS.indexOf(n.sim) >= 0 ? n.sim : 'NONE',
      operator: text(n.operator, 32),
      bars: num(n.bars, 0, 4, 0),
      number: unlocked ? text(n.number, 32) : '',
      holder: unlocked ? text(n.holder, 32) : '',
      founderApp: unlocked && n.founderApp === true,
      founderAppAvailable: unlocked && n.founderAppAvailable === true,
      choices: [],
      requestable: [],
      plan: unlocked ? cleanPlan(n.plan) : null
    };
    var i;
    if (unlocked && Array.isArray(n.choices)) {
      for (i = 0; i < n.choices.length && out.choices.length < SLOTS; i++) {
        var c = n.choices[i];
        if (c && typeof c === 'object' && integer(c.slot, 0, SLOTS - 1)) {
          out.choices.push({ slot: c.slot, number: text(c.number, 32), operator: text(c.operator, 32),
            validity: SIMS.indexOf(c.validity) > 0 ? c.validity : 'UNKNOWN' });
        }
      }
    }
    if (unlocked && Array.isArray(n.requestable)) {
      for (i = 0; i < n.requestable.length && out.requestable.length < REQUESTABLE; i++) {
        var o = n.requestable[i];
        if (o && typeof o === 'object' && typeof o.id === 'string' && OPERATOR_ID.test(o.id)) {
          out.requestable.push({ id: o.id, name: text(o.name, 32), bars: num(o.bars, 0, 4, 0) });
        }
      }
    }
    return out;
  }

  /** L'abonnement de la ligne (lot T6) tel que le serveur l'envoie, borné ; nul sans ligne. */
  function cleanPlan(p) {
    if (!p || typeof p !== 'object' || PLAN_REGIMES.indexOf(p.regime) < 0) {
      return null;
    }
    return { regime: p.regime, tariff: num(p.tariff, 0, Number.MAX_SAFE_INTEGER, 0), tariffText: text(p.tariffText, 96),
      nextTariff: typeof p.nextTariff === 'number' ? num(p.nextTariff, 0, Number.MAX_SAFE_INTEGER, 0) : null,
      nextTariffText: typeof p.nextTariffText === 'string' ? p.nextTariffText.slice(0, 96) : null,
      unpaid: num(p.unpaid, 0, Number.MAX_SAFE_INTEGER, 0), unpaidText: text(p.unpaidText, 96),
      suspended: p.suspended === true };
  }

  function clean(v) {
    var unlocked = v.lock === 'UNLOCKED';
    return {
      session: typeof v.session === 'number' ? v.session : 0,
      lock: LOCKS.indexOf(v.lock) >= 0 ? v.lock : 'LOCKED',
      battery: num(v.battery, 0, 100, 0),
      serverMillis: typeof v.serverMillis === 'number' && isFinite(v.serverMillis) ? v.serverMillis : Date.now(),
      zoneOffsetSeconds: num(v.zoneOffsetSeconds, -64800, 64800, 0),
      wallpaper: WALLPAPERS.indexOf(v.wallpaper) >= 0 ? v.wallpaper : 'aube',
      airplane: v.airplane === true,
      faceId: unlocked && v.faceId === true,
      owner: v.owner === true,
      ownerName: typeof v.ownerName === 'string' ? v.ownerName.slice(0, 32) : '',
      attemptsLeft: num(v.attemptsLeft, 0, 99, 0),
      lockoutSeconds: num(v.lockoutSeconds, 0, 604800, 0), // le plus haut lockoutMaxSeconds : sept jours
      last: typeof v.last === 'string' ? v.last : 'NONE',
      net: cleanNet(v.net, unlocked),
      echoUnread: unlocked ? num(v.echoUnread, 0, 999999, 0) : 0,
      shadowNew: unlocked && v.shadowNew === true,
      apps: unlocked ? cleanApps(v.apps) : [],
      mayorApp: unlocked && v.mayorApp === true
    };
  }

  // ------------------------------------------------------------------------------------------- Heure

  function two(n) { return n < 10 ? '0' + n : String(n); }

  function nowLocal() {
    return state.clockBase + (performance.now() - state.clockAt);
  }

  function tickClock() {
    if (!state.view) {
      return;
    }
    var d = new Date(nowLocal());
    var time = two(d.getUTCHours()) + ':' + two(d.getUTCMinutes());
    var date = DAYS[d.getUTCDay()] + ' ' + d.getUTCDate() + ' ' + MONTHS[d.getUTCMonth()];
    var nodes = document.querySelectorAll('[data-clock]');
    for (var i = 0; i < nodes.length; i++) {
      var text = nodes[i].getAttribute('data-clock') === 'time' ? time : date;
      if (nodes[i].textContent !== text) {
        nodes[i].textContent = text;
      }
    }
  }

  // ------------------------------------------------------------------------------------------- Barre d'état, fond

  /** Le fond montré : pendant l'assistant, celui que l'on est en train de choisir ; sinon celui du serveur. */
  function shownWallpaper() {
    if (state.screen === 'setup') {
      return state.setupWallpaper;
    }
    return state.view ? state.view.wallpaper : 'aube';
  }

  function paintWall() {
    $('wall').className = 'wall wp-' + shownWallpaper();
    var thumbs = document.querySelectorAll('.wz-thumb');
    for (var i = 0; i < thumbs.length; i++) {
      thumbs[i].classList.toggle('sel', thumbs[i].getAttribute('data-wp') === state.setupWallpaper);
    }
  }

  function paintStatic(v) {
    paintWall();

    phoneEl.classList.toggle('airplane', v.airplane);

    var pct = v.battery;
    var low = pct <= 20;
    $('st-batt-fill').style.width = pct + '%';
    $('st-batt').classList.toggle('low', low);
    $('st-batt').classList.toggle('full', pct >= 96);
    $('st-batt-num').textContent = String(pct);

    $('w-pct').textContent = pct + ' %';
    $('w-ring').style.setProperty('--p', String(pct));
    $('w-ring').classList.toggle('low', low);

    $('set-batt-pct').textContent = pct + ' %';
    $('set-batt-bar').style.width = pct + '%';
    $('set-batt-bar').parentNode.classList.toggle('low', low);

    var sw = $('sw-airplane');
    sw.classList.toggle('on', v.airplane);
    sw.setAttribute('aria-checked', v.airplane ? 'true' : 'false');
    var face = $('sw-faceid');
    face.classList.toggle('on', v.faceId);
    face.setAttribute('aria-checked', v.faceId ? 'true' : 'false');

    var thumbs = document.querySelectorAll('.thumb');
    for (var i = 0; i < thumbs.length; i++) {
      thumbs[i].classList.toggle('sel', thumbs[i].getAttribute('data-wp') === v.wallpaper);
    }

    $('set-owner').textContent = 'Téléphone de ' + (v.ownerName || '—');
    $('wz-owner').textContent = 'Téléphone de ' + (v.ownerName || '—');
    paintNet(v);
  }

  // ------------------------------------------------------------------------------------------- Réseau (lot T2)

  /**
   * Ce que la barre d'état écrit à la place de l'opérateur. La page ne devine rien : verrouillé, la vue ne dit que
   * « aucune carte », « non reconnue » ou « présente » (ACTIVE), et 0 barre s'y lit « Pas de service », quelle qu'en soit
   * la raison (mode avion compris : son drapeau n'est pas envoyé verrouillé).
   */
  function carrierKey(v) {
    var n = v.net;
    var unlocked = v.lock === 'UNLOCKED';
    if (unlocked && v.airplane) {
      return 'AIRPLANE';
    }
    if (n.sim === 'NONE') {
      return 'NO_SIM';
    }
    if (n.sim === 'UNKNOWN') {
      return 'UNRECOGNIZED';
    }
    if (unlocked && n.sim === 'SUSPENDED') {
      return 'SUSPENDED';
    }
    if (unlocked && n.sim === 'DEACTIVATED') {
      return 'INACTIVE';
    }
    // Des barres suffisent : la ligne d'office (freeLine) n'a pas de nom d'opérateur, et rien ne s'écrit alors.
    return n.bars > 0 ? 'OPERATOR' : 'NO_SERVICE';
  }

  function carrierText(v) {
    var key = carrierKey(v);
    return key === 'OPERATOR' ? (v.net.operator || '') : STATUS_TEXTS[key];
  }

  /**
   * La carte logée en une ligne (Réglages, tête de la feuille) : le numéro d'une ligne (carte active ou suspendue),
   * sinon son état. L'état vient de la vue, jamais d'un numéro vide : une carte désactivée n'a pas de numéro sans être
   * « non reconnue » pour autant (PhoneStatusText.card, côté Java).
   */
  function cardKey(sim) {
    return sim === 'NONE' ? 'NO_CARD' : sim === 'UNKNOWN' ? 'UNRECOGNIZED' : sim === 'DEACTIVATED' ? 'INACTIVE'
      : 'NUMBER';
  }

  function cardText(n) {
    var key = cardKey(n.sim);
    return key === 'NUMBER' ? (n.number || '—') : STATUS_TEXTS[key];
  }

  /** « Demander une carte » : ni avec une carte active ni en mode avion (PhoneStatusText.requestOffered). */
  function requestOffered(v) {
    return v.net.sim !== 'ACTIVE' && !v.airplane;
  }

  function paintBars(el, bars) {
    var cells = el.children;
    for (var i = 0; i < cells.length; i++) {
      cells[i].classList.toggle('on', i < bars);
    }
  }

  /** L'opérateur et l'état d'une ligne (feuille « Carte SIM ») ; rien sans ligne : l'état est déjà en tête. */
  function simStateText(n) {
    if (n.sim !== 'ACTIVE' && n.sim !== 'SUSPENDED') {
      return '';
    }
    var st = n.sim === 'ACTIVE' ? 'Active' : STATUS_TEXTS.SUSPENDED;
    return (n.operator ? n.operator + ' · ' : '') + st;
  }

  function paintNet(v) {
    var n = v.net;
    var key = carrierKey(v);
    var carrier = carrierText(v);
    $('st-carrier-left').textContent = carrier;
    $('st-carrier-right').textContent = carrier;
    // Un état plutôt que le nom de l'opérateur : écrit un peu plus petit, pour tenir entier.
    $('st-carrier-right').classList.toggle('st-msg', key !== 'OPERATOR');
    $('st-carrier-left').classList.toggle('st-msg', key !== 'OPERATOR');
    // Sans ligne (aucune carte, non reconnue, suspendue, inactive) : l'état prend la place des barres, vides de toute
    // façon. « Pas de service » garde ses quatre barres vides ; « Mode avion » a son avion.
    phoneEl.classList.toggle('no-line', key !== 'OPERATOR' && key !== 'NO_SERVICE' && key !== 'AIRPLANE');
    paintBars($('status-bars'), v.airplane ? 0 : n.bars);
    $('app-antenna').classList.toggle('gone', !n.founderApp);
    // Grisée quand le serveur le dit, et seulement alors : la page ne relit ni barres, ni carte, ni mode avion pour elle.
    $('app-antenna').classList.toggle('off', !n.founderAppAvailable);

    // Réglages : la carte, l'opérateur, l'abonnement.
    var line = cardKey(n.sim) === 'NUMBER';
    $('set-sim').textContent = cardText(n);
    var sub = $('set-sim-sub');
    sub.textContent = line ? (n.holder || 'SIM sans nom') + (n.sim === 'SUSPENDED' ? ' · ' + STATUS_TEXTS.SUSPENDED : '')
      : '';
    sub.classList.toggle('gone', !line);
    $('set-carrier').textContent = n.operator || '—';
    paintPlan(n.plan);

    // La feuille « Carte SIM ».
    $('sim-number').textContent = cardText(n);
    $('sim-holder').textContent = line ? (n.holder || 'SIM sans nom')
      : n.sim === 'NONE' ? 'Glissez une carte de votre inventaire' : '';
    var st = $('sim-state');
    st.textContent = simStateText(n);
    st.classList.toggle('warn', n.sim !== 'ACTIVE');
    $('sim-remove-group').classList.toggle('gone', n.sim === 'NONE');
    $('sim-pay-group').classList.toggle('gone', !(n.plan && n.plan.unpaid > 0));
    $('sim-pay').textContent = n.plan && n.plan.unpaid > 0
      ? "Payer l'impayé (" + planAmount(n.plan.unpaidText, n.plan.unpaid) + ')' : "Payer l'impayé";
    var offered = requestOffered(v);
    if (!offered) {
      state.requestsOpen = false;
    }
    $('sim-request').classList.toggle('disabled', !offered);
    paintChoices(n);
    paintRequests(n);
  }

  /** Une ligne de la feuille : un titre, une ligne fine dessous (facultative), une valeur à droite (facultative). */
  function simRow(id, label, sub, value, warn) {
    var r = document.createElement('div');
    r.className = 'row tap sim-row';
    r.id = id;
    var stack = document.createElement('div');
    stack.className = 'stack';
    var l = document.createElement('span');
    l.className = 'label';
    l.textContent = label;
    stack.appendChild(l);
    if (sub) {
      var s = document.createElement('span');
      s.className = 'sub';
      s.textContent = sub;
      stack.appendChild(s);
    }
    r.appendChild(stack);
    if (value !== null) {
      var val = document.createElement('span');
      val.className = 'value' + (warn ? ' warn' : '');
      val.textContent = value;
      r.appendChild(val);
    }
    return r;
  }

  function emptyRow(message) {
    var r = document.createElement('div');
    r.className = 'row empty';
    r.textContent = message;
    return r;
  }

  function clearBox(box) {
    while (box.firstChild) {
      box.removeChild(box.firstChild);
    }
  }

  function paintChoices(n) {
    var box = $('sim-choices');
    clearBox(box);
    if (n.choices.length === 0) {
      box.appendChild(emptyRow('Aucune carte ici'));
      return;
    }
    for (var i = 0; i < n.choices.length; i++) {
      var c = n.choices[i];
      var r = simRow('sim-choice-' + c.slot, c.number || '—', c.operator, VALIDITY_TEXT[c.validity],
        c.validity !== 'ACTIVE');
      r.setAttribute('data-slot', String(c.slot));
      box.appendChild(r);
    }
  }

  function paintRequests(n) {
    var box = $('sim-requests');
    clearBox(box);
    $('sim-request').classList.toggle('open', state.requestsOpen);
    if (!state.requestsOpen) {
      return;
    }
    if (n.requestable.length === 0) {
      box.appendChild(emptyRow('Aucun opérateur ici'));
      return;
    }
    for (var i = 0; i < n.requestable.length; i++) {
      var o = n.requestable[i];
      var r = simRow('request-' + o.id, o.name, '', null, false);
      r.setAttribute('data-op', o.id);
      var bars = document.createElement('span');
      bars.className = 'st-bars req-bars';
      for (var k = 0; k < 4; k++) {
        var cell = document.createElement('i');
        if (k < o.bars) {
          cell.className = 'on';
        }
        bars.appendChild(cell);
      }
      r.appendChild(bars);
      box.appendChild(r);
    }
  }

  function openSim() {
    if (state.screen !== 'settings' || phoneEl.classList.contains('sheet-open') || state.simOpen) {
      return;
    }
    state.simOpen = true;
    state.requestsOpen = false;
    if (state.view) {
      paintNet(state.view);
    }
    $('sim-scroll').scrollTop = 0;
    phoneEl.classList.add('sim-open');
    paintChrome();
    scheduleLayout();
  }

  function closeSim() {
    state.simOpen = false;
    state.requestsOpen = false;
    phoneEl.classList.remove('sim-open');
    paintChrome();
    scheduleLayout();
  }

  /** Un geste de carte : il part, et la page attend la vue du serveur (rien n'est changé avant). */
  function simGesture(message) {
    if (state.pending) {
      return;
    }
    startPending('sim');
    send(message);
  }

  function paintChrome() {
    var light = (state.screen === 'settings' || phoneEl.classList.contains('sheet-open')
      || phoneEl.classList.contains('sim-open') || phoneEl.classList.contains('ant-open')
      || phoneEl.classList.contains('tel-open') || phoneEl.classList.contains('msg-open')
      || (phoneEl.classList.contains('ph-open') && !phoneEl.classList.contains('pv-open'))
      || (phoneEl.classList.contains('ec-open') && !phoneEl.classList.contains('ecv-open'))
      || phoneEl.classList.contains('mi-open'))
      && !phoneEl.classList.contains('om-open') // Ombre est sombre : la barre d'état y reste claire
      && !phoneEl.classList.contains('call-open');
    $('status').classList.toggle('ink-dark', light && state.screen !== 'lock' && state.screen !== 'setup');
    phoneEl.classList.toggle('ink-dark', light && state.screen !== 'lock' && state.screen !== 'setup');
  }

  // ------------------------------------------------------------------------------------------- Abonnement (lot T6, tâche 5)

  // La page ne calcule rien : le régime vient du champ regime, les montants sont ceux que le jeu a écrits (les cuivres
  // bruts seulement si le texte manque). Réglages : la ligne « Abonnement » ; appli « Antenne » : sous chaque carte son
  // régime et son impayé, le total en tête des cartes, la taxe dans l'onglet du tarif.

  function planAmount(written, amount) {
    return written || coppers(amount);
  }

  /** Une ligne fine sous « Abonnement » : cachée quand elle n'a rien à dire. */
  function paintPlanSub(line, content) {
    line.textContent = content;
    line.classList.toggle('gone', content === '');
  }

  /** Réglages : la valeur et ses lignes fines ; sans plan (aucune ligne, ou pas le propriétaire), un tiret. */
  function paintPlan(p) {
    var value = '—';
    var next = '';
    var due = '';
    var cut = '';
    if (p) {
      if (p.regime === 'PREPAID') {
        value = 'Prépayée';
      } else if (p.regime === 'FOUNDER') {
        value = 'Gratuite (fondateur)';
      } else {
        value = planAmount(p.tariffText, p.tariff) + ' par jour';
        if (p.nextTariff !== null && p.nextTariff !== p.tariff) {
          next = 'Demain : ' + planAmount(p.nextTariffText, p.nextTariff);
        }
      }
      // Quel que soit le régime : les dettes d'avant restent dues à une carte devenue gratuite (/operator owner).
      if (p.unpaid > 0) {
        due = 'Impayé : ' + planAmount(p.unpaidText, p.unpaid);
      }
      if (p.suspended) {
        cut = 'Carte suspendue : seules les urgences passent';
      }
    }
    $('set-plan').textContent = value;
    paintPlanSub($('set-plan-next'), next);
    paintPlanSub($('set-plan-due'), due);
    paintPlanSub($('set-plan-cut'), cut);
    $('row-plan').classList.toggle('tall', next !== '' || due !== '' || cut !== '');
  }

  /** Sous une carte de l'appli « Antenne » : prépayée ou gratuite (sauf désactivée), puis son impayé. */
  function paintPlanCard(card, c) {
    if (c.state !== 'DEACTIVATED' && (c.regime === 'PREPAID' || c.regime === 'FOUNDER')) {
      card.appendChild(el('div', 'ant-line soft ant-regime', c.regime === 'PREPAID' ? 'Prépayée' : 'Gratuite'));
    }
    if (c.unpaid > 0) {
      card.appendChild(el('div', 'ant-line ant-unpaid', 'Impayé ' + planAmount(c.unpaidText, c.unpaid)));
    }
  }

  /** En tête des cartes : les impayés de toutes les pages. */
  function paintPlanTotal(v) {
    paintPlanSub($('ant-unpaid'), v.unpaidTotal > 0 ? 'Impayés : ' + planAmount(v.unpaidTotalText, v.unpaidTotal) : '');
  }

  function paintPlanTax(v) {
    $('ant-tax').textContent = v.taxPercent + '\u00a0%';
  }

  // ------------------------------------------------------------------------------------------- Écrans

  function setScreen(screen) {
    // « Tout est prêt » vers l'accueil : l'écran verrouillé, déjà sorti à gauche, ne doit pas glisser vers le haut ;
    // il redevient visible au prochain verrouillage.
    if (state.screen === 'ready' && screen !== 'ready') {
      phoneEl.classList.add('wz-skip');
    } else if (screen === 'lock' || screen === 'setup') {
      phoneEl.classList.remove('wz-skip');
    }
    state.screen = screen;
    if (screen !== 'home' && ant.open) {
      // Verrouillé, effacé : le serveur ferme le panneau de lui-même. Parti ailleurs (Réglages) pendant l'attente
      // cachée de l'icône grisée : l'appli ne s'ouvrira pas par-dessus, et si le serveur l'a ouverte, opClose la ferme.
      closeAntenna(ant.quiet);
    }
    if (screen !== 'home' && tel.open) {
      closeTel();
    }
    if (screen !== 'home' && msgs.open) {
      closeMsg();
    }
    if (screen !== 'home' && phs.open) {
      closePhotos();
    }
    if (screen !== 'home' && ecs.open) {
      closeEcho();
    }
    if (screen !== 'home' && oms.open) {
      closeShadow();
    }
    if (screen !== 'home' && mi.open) {
      closeMini();
    }
    if (screen !== 'settings' && state.simOpen) {
      state.simOpen = false;
      state.requestsOpen = false;
      phoneEl.classList.remove('sim-open');
    }
    phoneEl.classList.remove('scr-setup', 'scr-ready', 'scr-lock', 'scr-home', 'scr-settings', 'sos-open');
    phoneEl.classList.add('scr-' + screen);
    phoneEl.classList.toggle('app-open', screen === 'settings');
    paintWizard();
    paintWall();
    placePad();
    paintChrome();
    scheduleLayout();
  }

  // ------------------------------------------------------------------------------------------- Assistant

  /** Repart du début de l'assistant : Bonjour, fond du serveur (celui d'un téléphone neuf), rien de saisi. */
  function resetWizard(v) {
    stopHello();
    state.wizard = 'hello';
    state.setupWallpaper = v.wallpaper;
    state.setupFirst = null;
    state.helloIndex = 0;
    $('wz-word').textContent = HELLO[0];
    state.helloTimer = setTimeout(nextHello, HELLO_SHOW_MS);
  }

  /** « Bonjour » dans une langue, puis la suivante en fondu ; à la fin du tour, le français reste. */
  function nextHello() {
    state.helloTimer = null;
    if (state.helloIndex >= HELLO.length - 1) {
      return;
    }
    var word = $('wz-word');
    word.classList.add('fade');
    state.helloTimer = setTimeout(function () {
      state.helloIndex++;
      word.textContent = HELLO[state.helloIndex];
      word.classList.remove('fade');
      state.helloTimer = setTimeout(nextHello, HELLO_SHOW_MS);
    }, HELLO_FADE_MS);
  }

  /** Arrête le tour des langues et remet « Bonjour » (on quitte l'écran, ou on y revient). */
  function stopHello() {
    if (state.helloTimer) {
      clearTimeout(state.helloTimer);
      state.helloTimer = null;
    }
    state.helloIndex = HELLO.length - 1;
    $('wz-word').textContent = HELLO[HELLO.length - 1];
    $('wz-word').classList.remove('fade');
  }

  function wizardStep() {
    return state.screen === 'ready' ? 'ready' : state.screen === 'setup' ? state.wizard : null;
  }

  function paintWizard() {
    var step = wizardStep();
    var at = step === null ? -1 : WIZARD.indexOf(step);
    var panels = document.querySelectorAll('.wz-step');
    for (var i = 0; i < panels.length; i++) {
      var k = WIZARD.indexOf(panels[i].getAttribute('data-step'));
      panels[i].classList.toggle('cur', k === at);
      panels[i].classList.toggle('past', at >= 0 && k < at);
    }
    for (var j = 0; j < WIZARD.length; j++) {
      phoneEl.classList.toggle('wz-at-' + WIZARD[j], step === WIZARD[j]);
    }
    phoneEl.classList.toggle('wz-before-code', at >= 0 && at < WIZARD.indexOf('code'));
  }

  function goWizard(step) {
    if (state.screen !== 'setup' || state.pending || WIZARD.indexOf(step) < 0 || step === 'ready') {
      return;
    }
    if (state.wizard === 'hello') {
      stopHello();
    }
    // En entrant dans le code comme en le quittant (Retour), la saisie en cours est oubliée.
    state.setupFirst = null;
    clearEntry('lock');
    state.wizard = step;
    paintLockTexts();
    paintWizard();
    paintWall();
    placePad();
    scheduleLayout();
  }

  function chooseWallpaper(id) {
    if (state.screen !== 'setup' || state.wizard !== 'wallpaper' || WALLPAPERS.indexOf(id) < 0) {
      return;
    }
    state.setupWallpaper = id;
    paintWall();
  }

  function openSettings() {
    if (state.screen !== 'home') {
      return;
    }
    var icon = $('app-settings').querySelector('.app-icon').getBoundingClientRect();
    var box = phoneEl.getBoundingClientRect();
    $('settings').style.transformOrigin =
      Math.round(icon.left - box.left + icon.width / 2) + 'px ' + Math.round(icon.top - box.top + icon.height / 2) + 'px';
    $('settings-scroll').scrollTop = 0;
    $('nav').classList.remove('solid');
    setScreen('settings');
  }

  function closeSettings() {
    if (state.screen === 'settings' && !phoneEl.classList.contains('sheet-open')) {
      setScreen('home');
    }
  }

  // ------------------------------------------------------------------------------------------- Saisie du code

  var entries = {
    lock: { value: '', dots: 'lock-dots', prompt: 'lock-prompt', msg: 'lock-msg' },
    sheet: { value: '', dots: 'sheet-dots', prompt: 'sheet-prompt', msg: 'sheet-msg' }
  };

  function activeEntry() {
    if (face.step === 'scan') {
      return null; // déverrouillé par le visage : aucun code à saisir pendant l'animation
    }
    if (phoneEl.classList.contains('alert-open') || phoneEl.classList.contains('sim-open')
      || phoneEl.classList.contains('call-open')) {
      return null;
    }
    if (phoneEl.classList.contains('sheet-open')) {
      return 'sheet';
    }
    if (state.screen === 'lock' || (state.screen === 'setup' && state.wizard === 'code')) {
      return 'lock';
    }
    return null;
  }

  function placePad() {
    var slot = phoneEl.classList.contains('sheet-open') ? $('sheet-slot')
      : (state.screen === 'lock' || state.screen === 'setup') ? $('lock-slot') : null;
    var pad = $('pad');
    if (slot) {
      if (pad.parentNode !== slot) {
        slot.appendChild(pad);
      }
      pad.classList.remove('pad-park');
    } else if (state.screen === 'home' || state.screen === 'settings') {
      // Le clavier attend dans l'écran verrouillé, caché par lui (il glisse avec lui au déverrouillage).
      if (pad.parentNode !== $('lock-slot')) {
        $('lock-slot').appendChild(pad);
      }
    }
    pad.classList.toggle('off', lockedOut() && slot === $('lock-slot'));
  }

  function paintDots(name) {
    var e = entries[name];
    var dots = $(e.dots).children;
    for (var i = 0; i < dots.length; i++) {
      dots[i].classList.toggle('on', i < e.value.length);
    }
  }

  function clearEntry(name) {
    entries[name].value = '';
    paintDots(name);
  }

  function setText(id, text) {
    $(id).textContent = text;
  }

  function shake(name, then) {
    var el = $(entries[name].dots);
    el.classList.remove('shake');
    void el.offsetWidth; // relance l'animation
    el.classList.add('shake');
    var done = false;
    function end() {
      if (done) {
        return;
      }
      done = true;
      el.classList.remove('shake');
      clearEntry(name);
      if (then) {
        then();
      }
    }
    el.addEventListener('animationend', end, { once: true });
    setTimeout(end, 650);
  }

  function lockedOut() {
    return state.lockoutEnd > 0 && performance.now() < state.lockoutEnd;
  }

  function press(k) {
    var name = activeEntry();
    if (!name || state.pending) {
      return;
    }
    if (name === 'lock' && lockedOut()) {
      return;
    }
    var e = entries[name];
    if (name === 'lock' && state.faceMsg) {
      state.faceMsg = false;
      paintLockTexts();
    }
    if (k === 'back') {
      e.value = e.value.slice(0, -1);
      paintDots(name);
      return;
    }
    if (!/^[0-9]$/.test(k) || e.value.length >= CODE_LENGTH) {
      return;
    }
    e.value += k;
    paintDots(name);
    if (e.value.length === CODE_LENGTH) {
      var code = e.value;
      // Un court temps pour voir le quatrième point se remplir.
      setTimeout(function () {
        // Retour arrière, fermeture ou changement d'écran pendant le délai : la saisie n'est plus ce code, rien ne part.
        if (entries[name].value !== code || activeEntry() !== name || state.pending) {
          return;
        }
        if (name === 'lock') {
          lockComplete(code);
        } else {
          sheetComplete(code);
        }
      }, 140);
    }
  }

  /** Le code parti n'est plus gardé ; les points restent peints (le glissement du déverrouillage les emporte). */
  function forget(name) {
    entries[name].value = '';
  }

  function startPending(kind) {
    clearPending();
    state.pending = {
      kind: kind,
      timer: setTimeout(function () {
        // Pas de réponse (geste trop rapproché, ignoré par le serveur) : on rend la main.
        state.pending = null;
        clearEntry('lock');
        clearEntry('sheet');
      }, PENDING_MS)
    };
  }

  function clearPending() {
    if (state.pending) {
      clearTimeout(state.pending.timer);
      state.pending = null;
    }
  }

  function lockComplete(code) {
    if (state.screen === 'setup') {
      if (state.setupFirst === null) {
        state.setupFirst = code;
        clearEntry('lock');
        setText('lock-prompt', 'Confirmez le code');
        setText('lock-msg', 'Saisissez à nouveau les quatre chiffres');
        return;
      }
      if (state.setupFirst !== code) {
        state.setupFirst = null;
        setText('lock-msg', 'Les codes ne correspondent pas. Recommencez.');
        shake('lock', function () { setText('lock-prompt', 'Choisissez un code'); });
        return;
      }
      state.setupFirst = null;
      startPending('setup');
      send({ a: 'setup', code: code, wallpaper: state.setupWallpaper });
      forget('lock');
      return;
    }
    if (state.screen === 'lock') {
      startPending('unlock');
      send({ a: 'unlock', code: code });
      forget('lock');
    }
  }

  function waitText(seconds) {
    var m = Math.floor(seconds / 60);
    var s = seconds % 60;
    var form = seconds < WAIT_MINUTES_FROM ? 'SECONDS' : s === 0 ? 'MINUTES' : 'MINUTES_SECONDS';
    return WAIT_TEXTS[form].replace('{m}', String(m)).replace('{s}', String(form === 'SECONDS' ? seconds : s));
  }

  function paintLockTexts() {
    if (state.screen === 'setup') {
      setText('lock-prompt', state.setupFirst === null ? 'Choisissez un code' : 'Confirmez le code');
      setText('lock-msg', state.setupFirst === null ? 'Quatre chiffres pour protéger ce téléphone'
        : 'Saisissez à nouveau les quatre chiffres');
      return;
    }
    if (lockedOut()) {
      var s = Math.max(1, Math.ceil((state.lockoutEnd - performance.now()) / 1000));
      setText('lock-prompt', 'Téléphone bloqué');
      setText('lock-msg', 'Réessayez dans ' + waitText(s));
      return;
    }
    setText('lock-prompt', 'Saisissez le code');
    setText('lock-msg', state.faceMsg ? 'Visage non reconnu : retire ton casque ou ta cagoule'
      : state.showAttempts && state.view ? 'Essais restants : ' + state.view.attemptsLeft : '');
  }

  function tickLockout() {
    if (state.lockoutEnd > 0 && !lockedOut()) {
      // Fin du blocage : le serveur a remis le compte à zéro.
      state.lockoutEnd = 0;
      state.showAttempts = false;
      placePad();
      scheduleLayout(0);
    }
    if (state.screen === 'lock') {
      paintLockTexts();
    }
  }

  // ------------------------------------------------------------------------------------------- Feuille du code

  var SHEET_STEPS = {
    change: ['Saisissez l\'ancien code', 'Saisissez le nouveau code', 'Confirmez le nouveau code'],
    erase: ['Saisissez le code'],
    faceid: ['Saisissez le code']
  };
  var SHEET_TITLES = { change: 'Modifier le code', erase: 'Effacer le téléphone', faceid: 'Face ID' };
  var SHEET_HINTS = { change: '', erase: 'Le code est demandé avant d\'effacer',
    faceid: 'Le code est demandé pour activer Face ID' };

  function openSheet(mode) {
    state.sheet = { mode: mode, step: 0, old: null, fresh: null };
    setText('sheet-title', SHEET_TITLES[mode]);
    sheetStep(0, SHEET_HINTS[mode], false);
    clearEntry('sheet');
    phoneEl.classList.add('sheet-open');
    placePad();
    paintChrome();
    scheduleLayout();
  }

  function closeSheet() {
    state.sheet = null;
    phoneEl.classList.remove('sheet-open');
    clearEntry('sheet');
    placePad();
    paintChrome();
    scheduleLayout();
  }

  function sheetStep(step, message, error) {
    state.sheet.step = step;
    setText('sheet-prompt', SHEET_STEPS[state.sheet.mode][step]);
    setText('sheet-msg', message || '');
    $('sheet-msg').classList.toggle('err', !!error);
  }

  function sheetComplete(code) {
    var s = state.sheet;
    if (!s) {
      return;
    }
    if (s.mode === 'faceid') {
      startPending('faceId');
      send({ a: 'faceId', on: true, code: code });
      forget('sheet');
      return;
    }
    if (s.mode === 'erase') {
      clearEntry('sheet');
      showAlert('Effacer le téléphone ?',
        'Le code, le propriétaire et les réglages seront supprimés. Cette action est définitive.',
        [{ label: 'Annuler', strong: false, run: null },
          { label: 'Effacer', danger: true, run: function () {
            startPending('erase');
            send({ a: 'erase', code: code });
          } }]);
      return;
    }
    if (s.step === 0) {
      s.old = code;
      clearEntry('sheet');
      sheetStep(1, '', false);
    } else if (s.step === 1) {
      s.fresh = code;
      clearEntry('sheet');
      sheetStep(2, '', false);
    } else if (s.fresh !== code) {
      s.fresh = null;
      shake('sheet', function () { sheetStep(1, 'Les codes ne correspondent pas. Recommencez.', true); });
    } else {
      startPending('changeCode');
      send({ a: 'changeCode', old: s.old, new: code });
      s.old = null;
      s.fresh = null;
      forget('sheet');
    }
  }

  function notOwner(what) {
    showAlert('Code', what, [{ label: 'OK', strong: true, run: null }]);
  }

  // ------------------------------------------------------------------------------------------- Alerte et bandeau

  function showAlert(title, message, buttons) {
    setText('alert-title', title);
    setText('alert-msg', message);
    for (var i = 0; i < 2; i++) {
      var b = $('alert-' + i);
      var spec = buttons[i];
      b.className = 'alert-btn' + (!spec ? ' gone' : spec.danger ? ' danger' : spec.strong ? ' strong' : '');
      b.textContent = spec ? spec.label : '';
      state.alertActions[i] = spec ? spec.run : null;
    }
    phoneEl.classList.add('alert-open');
    scheduleLayout();
  }

  function alertButton(i) {
    if (!phoneEl.classList.contains('alert-open')) {
      return;
    }
    var run = state.alertActions[i];
    closeAlert();
    if (run) {
      run();
    }
    scheduleLayout();
  }

  /** Ferme l'alerte sans jouer aucun de ses boutons. */
  function closeAlert() {
    state.alertActions = [null, null];
    phoneEl.classList.remove('alert-open');
  }

  var toastTimer = null;

  function toast(text) {
    setText('toast-text', text);
    $('toast').classList.add('show');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(function () { $('toast').classList.remove('show'); }, 2200);
  }

  // ------------------------------------------------------------------------------------------- Rendu d'une vue

  function render(raw) {
    if (!raw || typeof raw !== 'object' || !finite(raw.session) || !finite(raw.serverMillis)) {
      return; // vue incomplète : on n'invente ni la session ni l'heure, l'écran reste tel quel
    }
    var v = clean(raw);
    var fresh = state.session !== v.session || state.view === null;
    var before = fresh ? null : state.view.lock;
    clearPending();

    state.view = v;
    state.session = v.session;
    state.clockBase = v.serverMillis + v.zoneOffsetSeconds * 1000;
    state.clockAt = performance.now();

    if (fresh) {
      // Nouvelle session : tout repart de zéro, sans animation.
      phoneEl.classList.add('no-anim');
      phoneEl.classList.remove('sheet-open', 'alert-open', 'sim-open');
      closeAntenna(false);
      closeTel();
      closeMsg();
      closeEcho();
      forgetEcho();
      closeShadow();
      forgetShadow();
      closeMini();
      forgetMinis();
      msgs.requested = false;
      msgs.loaded = false;
      stopEnding();
      call.view = null;
      call.shown = false;
      call.dialAt = 0;
      state.sheet = null;
      state.simOpen = false;
      state.requestsOpen = false;
      state.setupFirst = null;
      state.showAttempts = false;
      state.faceMsg = false;
      clearEntry('lock');
      clearEntry('sheet');
    }

    state.lockoutEnd = v.lockoutSeconds > 0 ? performance.now() + v.lockoutSeconds * 1000 : 0;
    echoView(v);
    shadowView(v);
    miView(v);

    paintStatic(v);
    tickClock();

    if (v.lock !== before) {
      if (v.lock !== 'UNLOCKED') {
        phoneEl.classList.remove('sheet-open', 'alert-open', 'sim-open');
        state.sheet = null;
        state.simOpen = false;
        state.requestsOpen = false;
        clearEntry('lock');
        state.setupFirst = null;
        state.showAttempts = false;
      }
      if (v.lock === 'SETUP') {
        resetWizard(v); // téléphone neuf (ou effacé) : l'assistant reprend au début
      } else {
        stopHello();
      }
      stopFace();
      state.faceMsg = false;
      if (fresh && v.lock === 'UNLOCKED' && v.last === 'FACE_UNLOCKED') {
        // Ouvert par le visage : l'écran verrouillé, le temps de l'animation, puis l'accueil.
        setScreen('lock');
        faceUnlock();
      } else {
        // SETUP puis UNLOCKED dans la même session : notre code vient d'être posé, « Tout est prêt ».
        setScreen(v.lock === 'SETUP' ? 'setup' : v.lock === 'LOCKED' ? 'lock' : before === 'SETUP' ? 'ready' : 'home');
      }
    }

    handleLast(v);
    // La liste des conversations (la pastille de l'icône) : une demande par session déverrouillée.
    if (v.lock === 'UNLOCKED') {
      if (!msgs.requested) {
        msgs.requested = true;
        send({ a: 'msgList' });
      }
    } else {
      msgs.requested = false;
    }
    paintCall(); // le verrou change ce que l'écran d'appel permet (silence, haut-parleur)

    if (state.screen === 'lock' || state.screen === 'setup') {
      paintLockTexts();
    }
    placePad();
    paintChrome();

    if (fresh) {
      void phoneEl.offsetWidth;
      // Un délai plutôt que requestAnimationFrame : il ne vient pas tant que la page n'est pas peinte.
      setTimeout(function () { phoneEl.classList.remove('no-anim'); }, 60);
    }
    scheduleLayout();
  }

  function handleLast(v) {
    var last = v.last;
    if (last === 'NONE') {
      return;
    }
    var inSheet = state.sheet !== null && phoneEl.classList.contains('sheet-open');
    if (Object.prototype.hasOwnProperty.call(SIM_TOASTS, last)) {
      toast(SIM_TOASTS[last]);
      return;
    }
    if (last === 'NO_NETWORK' && ant.open && ant.waiting) {
      closeAntenna(false); // l'appli ne s'est pas ouverte côté serveur
    }
    if (Object.prototype.hasOwnProperty.call(SIM_ALERTS, last)) {
      showAlert(SIM_ALERTS[last][0], SIM_ALERTS[last][1], [{ label: 'OK', strong: true, run: null }]);
      return;
    }
    if (last === 'NOT_OWNER' && state.simOpen) {
      showAlert('Carte SIM', 'Seul le propriétaire peut le faire.', [{ label: 'OK', strong: true, run: null }]);
      return;
    }
    if (last === 'WRONG_CODE') {
      if (inSheet) {
        var left = 'Essais restants : ' + v.attemptsLeft;
        if (state.sheet.mode === 'change') {
          state.sheet.old = null;
          state.sheet.fresh = null;
          shake('sheet', function () { sheetStep(0, 'Ancien code incorrect. ' + left, true); });
        } else {
          shake('sheet', function () { sheetStep(0, 'Code incorrect. ' + left, true); });
        }
      } else if (state.screen === 'lock') {
        state.showAttempts = true;
        shake('lock');
      }
    } else if (last === 'LOCKED_OUT') {
      // Le serveur a reverrouillé la session : la vue est LOCKED, avec lockoutSeconds.
      if (state.screen === 'lock') {
        state.showAttempts = false;
        shake('lock');
      }
    } else if (last === 'INVALID_CODE') {
      if (inSheet) {
        shake('sheet', function () { sheetStep(state.sheet ? state.sheet.step : 0, 'Code non valide.', true); });
      } else {
        shake('lock', function () { setText('lock-msg', 'Code non valide.'); });
      }
    } else if (last === 'CODE_CHANGED') {
      if (inSheet) {
        closeSheet();
      }
      toast('Code modifié');
    } else if (last === 'NOT_OWNER') {
      var mode = inSheet ? state.sheet.mode : 'change';
      if (inSheet) {
        closeSheet();
      }
      notOwner(mode === 'erase' ? 'Seul le propriétaire peut effacer le téléphone'
        : mode === 'faceid' ? 'Seul le propriétaire peut régler Face ID'
          : 'Seul le propriétaire peut modifier le code');
    } else if (last === 'FACE_ID_ON' || last === 'FACE_ID_OFF') {
      if (inSheet && state.sheet.mode === 'faceid') {
        closeSheet();
      }
      toast(last === 'FACE_ID_ON' ? 'Face ID activé' : 'Face ID désactivé');
    } else if (last === 'FACE_NOT_RECOGNIZED' && state.screen === 'lock') {
      faceFail();
    }
  }

  // ------------------------------------------------------------------------------------------- Face ID

  // L'issue vient du serveur, à l'ouverture : la page ne fait que la montrer. Déverrouillé par le visage : balayage, coche,
  // puis l'écran verrouillé glisse vers l'accueil. Visage couvert : les points tremblent, le pavé reste, « Visage non
  // reconnu » jusqu'au premier chiffre.
  var FACE_SCAN_MS = 900;
  var FACE_OK_MS = 520;
  var FACE_FAIL_MS = 120;
  var FACE_SLIDE_MS = 650; // le glissement de l'écran verrouillé (0,55 s, phone.css)
  var face = { timer: null, step: null };

  function stopFace() {
    clearTimeout(face.timer);
    face.timer = null;
    face.step = null;
    phoneEl.classList.remove('face-scan', 'face-ok', 'face-fail');
  }

  function faceUnlock() {
    stopFace();
    face.step = 'scan';
    setText('lock-face-label', 'Face ID');
    phoneEl.classList.add('face-scan');
    face.timer = setTimeout(function () {
      phoneEl.classList.add('face-ok');
      face.timer = setTimeout(function () {
        // L'écran verrouillé glisse vers le haut avec le glyphe : le pavé ne reparaît pas pendant le glissement.
        face.step = 'done';
        if (state.view && state.view.lock === 'UNLOCKED' && state.screen === 'lock') {
          setScreen('home');
        }
        face.timer = setTimeout(stopFace, FACE_SLIDE_MS);
      }, FACE_OK_MS);
    }, FACE_SCAN_MS);
  }

  function faceFail() {
    stopFace();
    state.faceMsg = true;
    paintLockTexts();
    // Après le premier tic de la page : les points tremblent une fois, le pavé reste en place.
    face.timer = setTimeout(function () { face.timer = null; shake('lock'); }, FACE_FAIL_MS);
  }

  // ------------------------------------------------------------------------------------------- Appli « Antenne » (T2)

  // Java appelle window.phone.antenna(view) à chaque vue de l'opérateur (toutes les 20 tics si elle change, et après
  // chaque geste), window.phone.antenna(null) quand le serveur ferme le panneau, et window.phone.antennaStatus(texte)
  // pour le retour d'un geste (la ligne d'état). La page n'a aucune règle : elle montre la vue, ne cache un bouton que
  // selon rights, et envoie des gestes (opTariff, opIssue, opRefuse, opAnonymous, opSuspend, opReactivate, opReplace,
  // opDeactivate, opMain, opPage, opClose) que le serveur rejoue. « Désactiver » (tâche 15) est irréversible : le premier
  // toucher n'envoie rien, le bouton dit « Confirmer ? » ; seul un second toucher sur la même carte dans les
  // CONFIRM_MS millisecondes envoie opDeactivate. Cette attente vit dans la page (le serveur juge le geste confirmé).
  var UUID_RE = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;
  var MACHINE_STATES = ['STOPPED', 'RUNNING', 'NO_POWER', 'FAULT'];
  var MACHINE_TEXT = { STOPPED: "À l'arrêt", RUNNING: 'En marche', NO_POWER: 'Sans courant', FAULT: 'En panne' };
  var CARD_STATES = ['ACTIVE', 'SUSPENDED', 'DEACTIVATED'];
  var CARD_TEXT = { ACTIVE: 'Active', SUSPENDED: 'Suspendue', DEACTIVATED: 'Désactivée' };
  var RELAY_TEXT = { joignable: 'joignable', 'hors tension': 'hors tension', 'sans antenne': 'sans antenne' };
  var RELAY_CLASS = { joignable: 'up', 'hors tension': 'down', 'sans antenne': 'none' };
  var ANT_TABS = ['network', 'cards', 'tariff'];
  var ANT_SUB = { network: 'Réseau', cards: 'Cartes', tariff: 'Tarif' };
  var MAX_LIST = 32;
  var MAX_TARIFF = 1000000;
  var MAX_PAGE = 63;
  var STATUS_MS = 6000;
  var CONFIRM_MS = 5000;
  var CONFIRM_MIN_MS = 400; // un second toucher plus tôt (double-toucher machinal) ne confirme pas

  var ant = {
    open: false, // l'appli est à l'écran
    waiting: false, // ouverte, sa première vue pas encore reçue
    view: null,
    tab: 'network',
    field: '', // le tarif tapé
    focus: false,
    statusTimer: null,
    confirm: null, // l'identifiant de la carte dont « Désactiver » attend son second toucher
    confirmTimer: null,
    confirmAt: 0,
    quiet: false, // icône grisée touchée : le geste est parti, rien n'est montré tant que le serveur n'ouvre pas
    quietTimer: null
  };

  function bool(x) { return x === true; }

  function count(x) {
    return typeof x === 'number' && isFinite(x) ? Math.max(0, Math.floor(x)) : 0;
  }

  /** La vue, bornée comme le serveur la borne ; ce qui n'a pas la forme du contrat est laissé de côté. */
  function cleanAntenna(v) {
    var out = {
      session: typeof v.session === 'number' ? v.session : 0,
      name: text(v.name, 32),
      rights: { cards: bool(v.rights && v.rights.cards), tariff: bool(v.rights && v.rights.tariff) },
      tariff: count(v.tariff),
      tariffText: text(v.tariffText, 64),
      nextTariff: typeof v.nextTariff === 'number' && isFinite(v.nextTariff) ? count(v.nextTariff) : null,
      nextTariffText: text(v.nextTariffText, 64),
      cap: count(v.cap),
      capText: text(v.capText, 64),
      antennas: [],
      cards: { page: 0, pages: 1, total: 0, items: [] },
      requests: [],
      relay: [],
      unpaidTotal: count(v.unpaidTotal),
      unpaidTotalText: text(v.unpaidTotalText, 96),
      taxPercent: num(v.taxPercent, 0, 100, 0)
    };
    var i;
    var list = Array.isArray(v.antennas) ? v.antennas : [];
    for (i = 0; i < list.length && out.antennas.length < MAX_LIST; i++) {
      var a = list[i];
      if (a && typeof a === 'object' && typeof a.id === 'string' && UUID_RE.test(a.id)) {
        out.antennas.push({ id: a.id, dimension: text(a.dimension, 32), x: num(a.x, -3e7, 3e7, 0),
          y: num(a.y, -2048, 2048, 0), z: num(a.z, -3e7, 3e7, 0),
          state: MACHINE_STATES.indexOf(a.state) >= 0 ? a.state : 'STOPPED', standby: count(a.standby),
          clients: count(a.clients), traffic: count(a.traffic), total: count(a.total), feToday: count(a.feToday),
          feYesterday: count(a.feYesterday), main: bool(a.main), overReceive: bool(a.overReceive) });
      }
    }
    var c = v.cards && typeof v.cards === 'object' ? v.cards : {};
    out.cards.pages = num(c.pages, 1, MAX_PAGE + 1, 1);
    out.cards.page = num(c.page, 0, out.cards.pages - 1, 0);
    out.cards.total = count(c.total);
    list = Array.isArray(c.items) ? c.items : [];
    for (i = 0; i < list.length && out.cards.items.length < MAX_LIST; i++) {
      var k = list[i];
      if (k && typeof k === 'object' && typeof k.id === 'string' && UUID_RE.test(k.id)) {
        out.cards.items.push({ id: k.id, number: text(k.number, 32), holder: text(k.holder, 32),
          state: CARD_STATES.indexOf(k.state) >= 0 ? k.state : 'DEACTIVATED',
          regime: PLAN_REGIMES.indexOf(k.regime) >= 0 ? k.regime : '', unpaid: count(k.unpaid),
          unpaidText: text(k.unpaidText, 96) });
      }
    }
    list = Array.isArray(v.requests) ? v.requests : [];
    for (i = 0; i < list.length && out.requests.length < MAX_LIST; i++) {
      var r = list[i];
      if (r && typeof r === 'object' && typeof r.id === 'string' && UUID_RE.test(r.id)) {
        out.requests.push({ id: r.id, name: text(r.name, 32), at: finite(r.at) ? r.at : 0 });
      }
    }
    list = Array.isArray(v.relay) ? v.relay : [];
    for (i = 0; i < list.length && out.relay.length < MAX_LIST; i++) {
      var s = list[i];
      if (s && typeof s === 'object') {
        out.relay.push({ name: text(s.name, 32), antennas: count(s.antennas), inService: count(s.inService),
          status: Object.prototype.hasOwnProperty.call(RELAY_TEXT, s.status) ? s.status : 'sans antenne' });
      }
    }
    return out;
  }

  /** Un nombre groupé par milliers (espace fine insécable). */
  function group(n) {
    var s = String(n);
    var out = '';
    for (var i = 0; i < s.length; i++) {
      if (i > 0 && (s.length - i) % 3 === 0) {
        out += '\u202f';
      }
      out += s.charAt(i);
    }
    return out;
  }

  function coppers(n) {
    return group(n) + (n > 1 ? ' cuivres' : ' cuivre');
  }

  /** Une dimension sans l'espace de noms du jeu (« overworld »), celle d'un mod en entier (comme le panneau). */
  function dimension(id) {
    return id.indexOf('minecraft:') === 0 ? id.slice('minecraft:'.length) : id;
  }

  /** L'instant d'une demande, à l'heure locale du serveur : « le 24 novembre à 14:02 ». */
  function when(at) {
    if (!at || !state.view) {
      return '';
    }
    var d = new Date(at + state.view.zoneOffsetSeconds * 1000);
    return 'Demandée le ' + d.getUTCDate() + ' ' + MONTHS[d.getUTCMonth()] + ' à ' + two(d.getUTCHours()) + ':'
      + two(d.getUTCMinutes());
  }

  function el(tag, cls, content) {
    var e = document.createElement(tag);
    if (cls) {
      e.className = cls;
    }
    if (content !== undefined && content !== null) {
      e.textContent = content;
    }
    return e;
  }

  function button(id, label, cls) {
    var b = el('span', 'ant-btn' + (cls ? ' ' + cls : ''), label);
    b.id = id;
    return b;
  }

  function paintAntenna() {
    var v = ant.view;
    phoneEl.classList.toggle('ant-waiting', ant.waiting || !v);
    for (var t = 0; t < ANT_TABS.length; t++) {
      phoneEl.classList.toggle('ant-' + ANT_TABS[t], ant.tab === ANT_TABS[t]);
    }
    $('ant-sub').textContent = ANT_SUB[ant.tab];
    if (!v) {
      $('ant-title').textContent = 'Antenne';
      return;
    }
    $('ant-title').textContent = v.name || 'Antenne';
    paintNetworkTab(v);
    paintCardsTab(v);
    paintTariffTab(v);
  }

  function paintNetworkTab(v) {
    $('ant-antennas-head').textContent = 'Antennes (' + v.antennas.length + ')';
    var box = $('ant-antennas');
    clearBox(box);
    if (v.antennas.length === 0) {
      box.appendChild(emptyRow('Aucune antenne'));
    }
    for (var i = 0; i < v.antennas.length; i++) {
      var a = v.antennas[i];
      var row = el('div', 'row ant-row' + (a.overReceive ? ' over' : ''));
      row.appendChild(el('i', 'ant-dot ' + a.state));
      var top = el('div', 'ant-top');
      top.appendChild(el('span', 'ant-where', dimension(a.dimension) + ' · ' + a.x + ', ' + a.y + ', ' + a.z));
      if (a.main) {
        top.appendChild(el('span', 'ant-main', 'Principale'));
      } else if (v.rights.cards) {
        top.appendChild(button('op-main-' + a.id, 'Désigner', 'small'));
      }
      row.appendChild(top);
      var load = el('div', 'ant-line');
      load.appendChild(document.createTextNode(MACHINE_TEXT[a.state] + ' · '));
      load.appendChild(el('span', 'ant-total', group(a.total) + ' FE/t'));
      row.appendChild(load);
      row.appendChild(el('div', 'ant-line soft', 'Veille ' + group(a.standby) + ' · cartes ' + group(a.clients)
        + ' · trafic ' + group(a.traffic) + ' FE/t'));
      row.appendChild(el('div', 'ant-line soft', "Aujourd'hui " + group(a.feToday) + ' FE · hier '
        + group(a.feYesterday) + ' FE'));
      if (a.overReceive) {
        row.appendChild(el('div', 'ant-over', 'Au-delà de la réception : elle consomme plus qu\'elle ne reçoit'));
      }
      box.appendChild(row);
    }
    var relay = $('ant-relay');
    clearBox(relay);
    if (v.relay.length === 0) {
      relay.appendChild(emptyRow('Aucun opérateur'));
    }
    for (var j = 0; j < v.relay.length; j++) {
      var s = v.relay[j];
      var item = el('div', 'row ant-item');
      var head = el('div', 'ant-top');
      head.appendChild(el('span', 'ant-name', s.name));
      head.appendChild(el('span', 'ant-pill ' + RELAY_CLASS[s.status], RELAY_TEXT[s.status]));
      item.appendChild(head);
      item.appendChild(el('div', 'ant-line soft', s.antennas + (s.antennas > 1 ? ' antennes, ' : ' antenne, ')
        + s.inService + ' en service'));
      relay.appendChild(item);
    }
  }

  function paintCardsTab(v) {
    $('ant-requests-head').textContent = 'Demandes de carte (' + v.requests.length + ')';
    var badge = $('ant-badge');
    badge.textContent = v.requests.length > 0 ? String(v.requests.length) : '';
    badge.classList.toggle('gone', v.requests.length === 0);
    var box = $('ant-requests');
    clearBox(box);
    if (v.requests.length === 0) {
      box.appendChild(emptyRow('Aucune demande'));
    }
    for (var i = 0; i < v.requests.length; i++) {
      var r = v.requests[i];
      var item = el('div', 'row ant-item');
      var head = el('div', 'ant-top');
      head.appendChild(el('span', 'ant-name', r.name || '—'));
      item.appendChild(head);
      item.appendChild(el('div', 'ant-line soft', when(r.at)));
      if (v.rights.cards) {
        var btns = el('div', 'ant-btns');
        btns.appendChild(button('op-issue-' + r.id, 'Émettre', 'fill'));
        btns.appendChild(button('op-refuse-' + r.id, 'Refuser', 'red'));
        item.appendChild(btns);
      }
      box.appendChild(item);
    }
    $('ant-anonymous-group').classList.toggle('gone', !v.rights.cards);
    $('ant-cards-head').textContent = 'Cartes émises (' + v.cards.total + ')';
    paintPlanTotal(v);
    var list = $('ant-card-list');
    clearBox(list);
    if (v.cards.items.length === 0) {
      list.appendChild(emptyRow('Aucune carte'));
    }
    for (var k = 0; k < v.cards.items.length; k++) {
      var c = v.cards.items[k];
      var card = el('div', 'row ant-item');
      var top = el('div', 'ant-top');
      top.appendChild(el('span', 'ant-name', c.number || '—'));
      top.appendChild(el('span', 'ant-pill ' + c.state, CARD_TEXT[c.state]));
      card.appendChild(top);
      card.appendChild(el('div', 'ant-line soft', c.holder || 'SIM sans nom'));
      paintPlanCard(card, c);
      if (v.rights.cards && c.state !== 'DEACTIVATED') {
        var row = el('div', 'ant-btns');
        row.appendChild(button('op-card-' + c.id, c.state === 'ACTIVE' ? 'Suspendre' : 'Réactiver',
          c.state === 'ACTIVE' ? 'red' : ''));
        row.appendChild(button('op-replace-' + c.id, 'Remplacer', ''));
        row.appendChild(ant.confirm === c.id ? button('op-deact-' + c.id, 'Confirmer ?', 'confirm')
          : button('op-deact-' + c.id, 'Désactiver', 'red'));
        card.appendChild(row);
      }
      list.appendChild(card);
    }
    var pages = $('ant-pages');
    pages.classList.toggle('gone', v.cards.pages <= 1);
    $('op-page-prev').classList.toggle('off', v.cards.page <= 0);
    $('op-page-next').classList.toggle('off', v.cards.page + 1 >= v.cards.pages);
    $('ant-page-text').textContent = 'Page ' + (v.cards.page + 1) + ' sur ' + v.cards.pages;
  }

  function paintTariffTab(v) {
    // Les montants comme le panneau et la ligne d'état les écrivent (coupures, formatées par le jeu) ; les cuivres
    // bruts seulement si le texte manque.
    $('ant-tariff-today').textContent = v.tariffText || coppers(v.tariff);
    $('ant-tariff-next').textContent = v.nextTariff === null ? 'Inchangé' : (v.nextTariffText || coppers(v.nextTariff));
    $('ant-cap').textContent = v.capText || coppers(v.cap);
    paintPlanTax(v);
    $('ant-tariff-edit').classList.toggle('gone', !v.rights.tariff);
    $('ant-tariff-readonly').classList.toggle('gone', v.rights.tariff);
    if (!v.rights.tariff) {
      ant.focus = false;
      ant.field = '';
    }
    paintField();
  }

  function paintField() {
    $('ant-field-text').textContent = ant.field;
    $('op-tariff-field').classList.toggle('focus', ant.focus);
  }

  function antennaStatus(message) {
    var box = $('op-status');
    var t = text(message, 300);
    box.textContent = t;
    box.classList.toggle('gone', t === '');
    clearTimeout(ant.statusTimer);
    if (t !== '') {
      ant.statusTimer = setTimeout(function () { box.classList.add('gone'); }, STATUS_MS);
    }
  }

  /** Une vue de l'appli, ou null : le serveur a fermé le panneau. */
  function antenna(raw) {
    if (raw === null) {
      if (ant.open) {
        closeAntenna(false);
        toast('Antenne : liaison perdue, appli fermée');
      }
      return;
    }
    if (!raw || typeof raw !== 'object' || !finite(raw.session)) {
      return;
    }
    if (!ant.open || !state.view || state.view.lock !== 'UNLOCKED') {
      return; // fermée entre-temps : le geste opClose est déjà parti
    }
    ant.view = cleanAntenna(raw);
    ant.waiting = false;
    if (ant.quiet) {
      // Le serveur l'a ouverte malgré l'icône grisée (l'état a changé entre-temps) : on la montre.
      ant.quiet = false;
      clearTimeout(ant.quietTimer);
      showAntenna();
    }
    paintAntenna();
    scheduleLayout(150);
  }

  /**
   * Ouvre l'appli et envoie le geste. {@code quiet} (icône grisée, tâche 15 « message seul ») : le geste part, rien
   * n'est animé ; seul le message du serveur (« Pas de réseau. ») répond. La page ne décide rien : l'icône est grisée
   * d'après la vue du serveur, et si le serveur ouvre quand même le panneau, sa vue montre l'appli.
   */
  function openAntennaApp(quiet) {
    if (state.screen !== 'home' || ant.open || $('app-antenna').classList.contains('gone')) {
      return;
    }
    ant.open = true;
    ant.waiting = true;
    ant.view = null;
    ant.tab = 'network';
    ant.field = '';
    ant.focus = false;
    clearConfirm();
    clearTimeout(ant.quietTimer);
    ant.quiet = quiet === true;
    if (quiet) {
      // Sans réponse (geste freiné par le serveur), l'attente cachée s'éteint d'elle-même.
      ant.quietTimer = setTimeout(function () { if (ant.quiet && ant.waiting) { closeAntenna(true); } }, PENDING_MS);
      send({ a: 'antennaApp' });
      return;
    }
    showAntenna();
    send({ a: 'antennaApp' });
  }

  /** L'appli s'ouvre à l'écran, depuis l'icône. */
  function showAntenna() {
    var icon = $('app-antenna').querySelector('.app-icon').getBoundingClientRect();
    var box = phoneEl.getBoundingClientRect();
    $('antenna').style.transformOrigin =
      Math.round(icon.left - box.left + icon.width / 2) + 'px ' + Math.round(icon.top - box.top + icon.height / 2) + 'px';
    antennaStatus('');
    $('ant-scroll').scrollTop = 0;
    paintAntenna();
    phoneEl.classList.add('ant-open');
    paintChrome();
    scheduleLayout();
  }

  /** Oublie le premier toucher de « Désactiver ». */
  function clearConfirm() {
    clearTimeout(ant.confirmTimer);
    ant.confirmTimer = null;
    ant.confirm = null;
  }

  /**
   * « Désactiver » : le premier toucher arme (le bouton dit « Confirmer ? »), le second sur la même carte, entre
   * CONFIRM_MIN_MS et CONFIRM_MS plus tard, envoie ; plus tôt, il ne compte pas.
   */
  function deactivateTap(id) {
    if (ant.confirm === id) {
      if (Date.now() - ant.confirmAt < CONFIRM_MIN_MS) {
        return;
      }
      clearConfirm();
      send({ a: 'opDeactivate', id: id });
    } else {
      clearConfirm();
      ant.confirm = id;
      ant.confirmAt = Date.now();
      ant.confirmTimer = setTimeout(function () {
        clearConfirm();
        if (ant.open && ant.view) {
          paintAntenna();
          scheduleLayout(150);
        }
      }, CONFIRM_MS);
    }
    paintAntenna();
    scheduleLayout(150);
  }

  /** Ferme l'appli ; {@code tell} : le joueur l'a fermée, le serveur en est prévenu (opClose). */
  function closeAntenna(tell) {
    if (!ant.open) {
      return;
    }
    if (tell) {
      send({ a: 'opClose' });
    }
    ant.open = false;
    ant.waiting = false;
    ant.view = null;
    ant.focus = false;
    ant.field = '';
    ant.quiet = false;
    clearTimeout(ant.quietTimer);
    clearConfirm();
    antennaStatus('');
    phoneEl.classList.remove('ant-open', 'ant-waiting');
    paintChrome();
    scheduleLayout();
  }

  function antTab(tab) {
    if (ANT_TABS.indexOf(tab) < 0 || tab === ant.tab) {
      return;
    }
    ant.tab = tab;
    ant.focus = tab === 'tariff' && ant.focus;
    clearConfirm();
    $('ant-scroll').scrollTop = 0;
    paintAntenna();
    scheduleLayout(150);
  }

  function saveTariff() {
    if (!ant.view || !ant.view.rights.tariff || ant.field === '') {
      return;
    }
    var n = Number(ant.field);
    if (integer(n, 0, MAX_TARIFF)) {
      send({ a: 'opTariff', value: n });
    } else {
      // Revue de la tâche 10 (mineur 6) : jamais jeté sans un mot.
      antennaStatus('Au plus ' + group(MAX_TARIFF) + " cuivres : rien n'est envoyé.");
    }
    ant.field = '';
    paintField();
  }

  /** Une touche quand le champ du tarif a la main (et se voit) : chiffres, retour arrière, Entrée (enregistre). */
  function antennaKey(e) {
    if (!ant.open || !ant.focus || ant.tab !== 'tariff' || call.shown) {
      return false; // sous l'écran d'appel, rien ne part dans un champ caché
    }
    var k = keyOf(e);
    var c = e.keyCode || e.which || 0;
    if (k === null && (e.key === 'Enter' || c === 13)) {
      e.preventDefault();
      saveTariff();
      return true;
    }
    if (k === null) {
      return false;
    }
    e.preventDefault();
    if (k === 'back') {
      ant.field = ant.field.slice(0, -1);
    } else if (ant.field.length < 7 && !(ant.field === '0')) {
      ant.field += k;
    } else if (ant.field === '0') {
      ant.field = k;
    }
    paintField();
    return true;
  }

  /** Les touchers de l'appli ; chacun envoie un geste au serveur, change d'onglet, ou ferme. */
  function antennaTap(t) {
    if (t.closest('#op-close')) {
      closeAntenna(true);
      return;
    }
    var tab = t.closest('[data-tab]');
    if (tab) {
      antTab(tab.getAttribute('data-tab'));
      return;
    }
    var v = ant.view;
    if (!v) {
      return;
    }
    var field = t.closest('#op-tariff-field');
    ant.focus = !!field && v.rights.tariff;
    paintField();
    if (field) {
      return;
    }
    if (t.closest('#op-tariff-save')) {
      saveTariff();
      return;
    }
    if (t.closest('#op-anonymous')) {
      if (v.rights.cards) {
        send({ a: 'opAnonymous' });
      }
      return;
    }
    if (t.closest('#op-page-prev')) {
      if (v.cards.page > 0) {
        send({ a: 'opPage', n: v.cards.page - 1 });
      }
      return;
    }
    if (t.closest('#op-page-next')) {
      if (v.cards.page + 1 < v.cards.pages && v.cards.page + 1 <= MAX_PAGE) {
        send({ a: 'opPage', n: v.cards.page + 1 });
      }
      return;
    }
    var b = t.closest('.ant-btn');
    if (!b || !b.id) {
      return;
    }
    var m = /^op-(issue|refuse|card|replace|deact|main)-(.+)$/.exec(b.id);
    if (!m || !UUID_RE.test(m[2])) {
      return;
    }
    var id = m[2];
    if (m[1] === 'issue') {
      send({ a: 'opIssue', id: id });
    } else if (m[1] === 'refuse') {
      send({ a: 'opRefuse', id: id });
    } else if (m[1] === 'replace') {
      send({ a: 'opReplace', id: id });
    } else if (m[1] === 'deact') {
      deactivateTap(id);
    } else if (m[1] === 'main') {
      send({ a: 'opMain', id: id });
    } else {
      var card = null;
      for (var i = 0; i < v.cards.items.length; i++) {
        if (v.cards.items[i].id === id) {
          card = v.cards.items[i];
        }
      }
      if (card && card.state === 'ACTIVE') {
        send({ a: 'opSuspend', id: id });
      } else if (card && card.state === 'SUSPENDED') {
        send({ a: 'opReactivate', id: id });
      }
    }
  }

  /** Les boîtes de l'appli : fermeture, onglets, puis les boutons visibles de l'onglet ouvert. */
  function antennaRects(add) {
    add('op-close');
    for (var i = 0; i < ANT_TABS.length; i++) {
      add('op-tab-' + ANT_TABS[i]);
    }
    if (!ant.view) {
      return;
    }
    var sc = $('ant-scroll').getBoundingClientRect();
    var clip = { left: sc.left, top: sc.top, right: sc.right, bottom: sc.bottom };
    var pane = $('ant-' + ant.tab);
    var ids = pane.querySelectorAll('[id^="op-"]');
    for (var k = 0; k < ids.length; k++) {
      var e = ids[k];
      if (e.closest('.gone') || e.classList.contains('off')) {
        continue;
      }
      add(e.id, clip);
    }
  }

  // ------------------------------------------------------------------------------------------- Appels (T3, tâche 4b)

  // Java appelle window.phone.call(état | null) à chaque état d'appel de ce téléphone, et window.phone.directory(carnet)
  // quand le serveur envoie le carnet de la carte. La page n'a aucune règle : elle montre la phase reçue (entrant,
  // sortant, en cours, fin) et envoie des gestes que Java relit (le numéro de l'appel visé vient de Java, jamais d'ici).
  // Aucun numéro ni nom n'est écrit dans un journal.
  var PHASES = ['NONE', 'OUTGOING', 'INCOMING', 'ACTIVE'];
  var KINDS = ['OUTGOING', 'INCOMING', 'MISSED'];
  var MAX_CONTACTS = 100;
  var MAX_RECENTS = 50;
  var MAX_TEXT = 32;
  var DIAL_MAX = 15; // chiffres au clavier
  var ENDING_MS = 2000; // le message de fin reste environ deux secondes
  var DIAL_WAIT_MS = 4000; // une réponse à un appel composé arrive dans ce délai, ou n'arrive pas
  var DIGITS_RE = /^[0-9]{1,32}$/;
  // Les textes que la page écrit elle-même (les messages d'appel et de carnet viennent traduits de Java).
  var CALL_TEXTS = {
    INCOMING: 'Appel entrant',
    OUTGOING: 'Appel…',
    IN_CALL: 'Déjà en appel',
    BAD_NUMBER: 'Numéro invalide',
    BAD_NAME: 'Nom invalide'
  };
  var KIND_TEXT = { OUTGOING: 'Appel sortant', INCOMING: 'Appel entrant', MISSED: 'Appel manqué' };
  var TEL_TABS = ['recents', 'contacts', 'keypad'];
  var TEL_TITLES = { recents: 'Récents', contacts: 'Contacts', keypad: 'Clavier' };

  var call = {
    view: null, // l'appel en cours (phase OUTGOING, INCOMING ou ACTIVE), ou null
    shown: false, // l'écran d'appel est à l'écran (sinon l'île porte l'appel)
    ending: null, // { name, number, message } pendant le message de fin
    endTimer: null,
    base: 0, // secondes reçues
    at: 0, // performance.now() à la réception
    dialed: '', // le dernier numéro composé ici, et quand
    dialAt: 0,
    toggleTimer: null
  };

  var tel = {
    open: false,
    tab: 'recents',
    loaded: false, // un carnet est arrivé depuis l'ouverture
    contacts: [],
    recents: [],
    digits: '', // le clavier
    form: null // { edit: bool, number } : la feuille d'un contact
  };

  // « Partager mon numéro » (retours d'essai du 27/11) : la liste vient du serveur (phone.share), relue toutes les
  // SHARE_SCAN_MS tant que la feuille est ouverte ; un toucher envoie le numéro, le serveur juge et répond par un mot.
  var SHARE_SCAN_MS = 4000;
  var SHARE_ROWS = 16;
  var SHARE_MSG_MS = 3200;
  var share = {
    open: false,
    rows: null, // null : en attente de la première liste
    sent: {}, // numéro d'entité -> 'sending' : envoyé, en attente du mot du serveur
    timer: null,
    msgTimer: null
  };

  /** Un numéro lisible : « 0612345678 » devient « 06 12 34 56 78 » (paires depuis la gauche, comme SimNumbers). */
  function formatNumber(n) {
    if (!n) {
      return '';
    }
    if (n.length <= 2) {
      return n;
    }
    // Ligne d'office : « 5551234 » s'écrit « 555-1234 » (SimNumbers.format).
    if (n.indexOf('555') === 0) {
      return n.length > 3 ? '555-' + n.slice(3) : n;
    }
    var out = '';
    for (var i = 0; i < n.length; i += 2) {
      out += (i > 0 ? ' ' : '') + n.slice(i, i + 2);
    }
    return out;
  }

  function digitsOnly(x) {
    return typeof x === 'string' && DIGITS_RE.test(x) ? x : '';
  }

  /** L'état d'appel, borné comme le serveur le borne ; null ou incomplet se lit « aucun appel ». */
  function cleanCall(v) {
    v = v && typeof v === 'object' ? v : {};
    return {
      phase: PHASES.indexOf(v.phase) >= 0 ? v.phase : 'NONE',
      id: integer(v.id, 0, 2147483647) ? v.id : 0,
      number: digitsOnly(v.number),
      name: text(v.name, MAX_TEXT),
      seconds: num(v.seconds, 0, 2147483647, 0),
      muted: v.muted === true,
      speaker: v.speaker === true,
      message: text(v.message, 200),
      detail: text(v.detail, 96),
      cameraMine: v.cameraMine === true,
      cameraTheirs: v.cameraTheirs === true,
      world: v.world === true,
      worldAllowed: v.worldAllowed === true,
      texts: cleanTexts(v.texts)
    };
  }

  /** Les textes traduits par le jeu (lot T4, tache 9) : le libelle de la camera et la ligne de camera coupee. */
  function cleanTexts(raw) {
    raw = raw && typeof raw === 'object' ? raw : {};
    return { camera: text(raw.camera, 40), cameraOff: text(raw.cameraOff, 96), facetime: text(raw.facetime, 40),
      world: text(raw.world, 60) };
  }

  /** Les urgences (feature 95) : leur titre côté appelant, et côté secours (le détail dit l'appelant et sa position). */
  var EMERGENCY = {
    '17': { title: 'Police 17', incoming: 'Urgence police' },
    '15': { title: 'Secours 15', incoming: 'Urgence secours' }
  };

  function emergencyTitle(number, detail) {
    var e = Object.prototype.hasOwnProperty.call(EMERGENCY, number) ? EMERGENCY[number] : null;
    return !e ? '' : detail ? e.incoming : e.title;
  }

  function sosOpen(on) {
    phoneEl.classList.toggle('sos-open', on);
    scheduleLayout(150);
  }

  /** Le bouton « Urgence » de l'écran verrouillé et ses deux numéros ; vrai si le toucher était pour eux. */
  function sosTap(t) {
    if (state.screen !== 'lock') {
      return false;
    }
    if (t.closest('#lock-sos')) {
      sosOpen(true);
      return true;
    }
    if (!phoneEl.classList.contains('sos-open')) {
      return false;
    }
    if (t.closest('#sos-17') || t.closest('#sos-15')) {
      sosOpen(false);
      dial(t.closest('#sos-17') ? '17' : '15');
    } else if (t.closest('#sos-cancel')) {
      sosOpen(false);
    }
    return true;
  }

  function cleanDirectory(d) {
    d = d && typeof d === 'object' ? d : {};
    var out = { contacts: [], recents: [] };
    var i;
    var list = Array.isArray(d.contacts) ? d.contacts : [];
    for (i = 0; i < list.length && out.contacts.length < MAX_CONTACTS; i++) {
      var c = list[i];
      if (c && typeof c === 'object' && digitsOnly(c.number)) {
        out.contacts.push({ number: c.number, name: text(c.name, MAX_TEXT) });
      }
    }
    list = Array.isArray(d.recents) ? d.recents : [];
    for (i = 0; i < list.length && out.recents.length < MAX_RECENTS; i++) {
      var r = list[i];
      if (r && typeof r === 'object' && digitsOnly(r.number) && KINDS.indexOf(r.kind) >= 0) {
        out.recents.push({ number: r.number, name: text(r.name, MAX_TEXT), kind: r.kind,
          at: finite(r.at) ? Math.max(0, r.at) : 0, seconds: num(r.seconds, 0, 2147483647, 0) });
      }
    }
    return out;
  }

  /** « 1:05 », « 12:40 », « 1:02:09 ». */
  function duration(s) {
    var h = Math.floor(s / 3600);
    var m = Math.floor(s / 60) % 60;
    var r = s % 60;
    return (h > 0 ? h + ':' + two(m) : String(m)) + ':' + two(r);
  }

  function callSeconds() {
    return call.base + Math.max(0, Math.floor((performance.now() - call.at) / 1000));
  }

  /**
   * La première lettre d'un nom, ou rien (un numéro seul a la silhouette). Par point de code : un nom qui commence par
   * un emoji garde sa paire entière.
   */
  function initial(name) {
    var t = name.trim();
    return t ? Array.from(t)[0].toUpperCase() : '';
  }

  /** Une copie d'un dessin modèle de la page (#tpl) : aucune page du mod ne fabrique de balise depuis une chaîne. */
  function icon(id) {
    var c = $(id).cloneNode(true);
    c.removeAttribute('id');
    return c;
  }

  function paintAvatar(box, name) {
    clearBox(box);
    var letter = initial(name);
    if (letter) {
      box.textContent = letter;
      return;
    }
    box.appendChild(icon('tpl-person'));
  }

  function paintCall() {
    var v = call.view;
    var e = call.ending;
    var open = call.shown && (v !== null || e !== null);
    phoneEl.classList.toggle('call-open', open);
    phoneEl.classList.toggle('call-incoming', !e && v !== null && v.phase === 'INCOMING');
    phoneEl.classList.toggle('call-live', !e && v !== null && v.phase !== 'INCOMING');
    phoneEl.classList.toggle('call-ended', e !== null);
    if (open) {
      var name = e ? e.name : v.name;
      var number = e ? e.number : v.number;
      var sos = emergencyTitle(number, e ? e.detail : v.detail);
      var shown = sos || name || formatNumber(number) || '—';
      $('call-name').textContent = shown;
      $('call-name').classList.toggle('long', shown.length > 16);
      paintAvatar($('call-avatar'), sos ? '' : name);
      // Un appelant inconnu (ni urgence, ni nom, ni contact) peut être ajouté au carnet, téléphone déverrouillé.
      phoneEl.classList.toggle('call-unknown', !sos && !name && !!number && DIGITS_RE.test(number)
        && !nameOf(number) && !!state.view && state.view.lock === 'UNLOCKED');
      paintCallSub();
      var locked = !state.view || state.view.lock !== 'UNLOCKED';
      $('call-mute').classList.toggle('on', !!v && v.muted);
      $('call-speaker').classList.toggle('on', !!v && v.speaker);
      // Verrouillé, le serveur refuse le silence et le haut-parleur : la page les montre éteints, sans geste.
      $('call-mute').classList.toggle('off', locked);
      $('call-speaker').classList.toggle('off', locked);
      // FaceTime : le cadre reserve se montre des qu'une des deux cameras est allumee (appel decroche seulement).
      var face = !!v && v.phase === 'ACTIVE' && !e && (v.cameraMine || v.cameraTheirs);
      phoneEl.classList.toggle('call-face-on', face);
      $('call-camera').classList.toggle('on', !!v && v.cameraMine);
      $('call-camera').classList.toggle('off', locked);
      // « Caméra : voir le monde » : réglage de ce client, proposé quand ma caméra est allumée et que le serveur le permet.
      var worldChoice = !!v && v.phase === 'ACTIVE' && !e && v.cameraMine && v.worldAllowed;
      phoneEl.classList.toggle('call-world-on', worldChoice);
      $('call-world').classList.toggle('on', !!v && v.world);
      $('call-world').classList.toggle('off', locked);
      if (v) {
        $('call-world-label').textContent = v.texts.world;
        $('call-camera-label').textContent = v.texts.camera;
        $('facetime-off').textContent = v.cameraTheirs ? '' : v.texts.cameraOff;
      }
    } else {
      phoneEl.classList.remove('call-face-on');
      phoneEl.classList.remove('call-world-on');
      phoneEl.classList.remove('call-unknown');
    }
    paintIsland();
    paintChrome();
  }

  function paintCallSub() {
    var v = call.view;
    var sub = call.ending ? call.ending.message
      : !v ? '' : v.detail ? v.detail + (v.phase === 'ACTIVE' ? ' · ' + duration(callSeconds()) : '')
        : v.phase === 'INCOMING' ? CALL_TEXTS.INCOMING : v.phase === 'OUTGOING' ? CALL_TEXTS.OUTGOING
          : duration(callSeconds());
    if ($('call-sub').textContent !== sub) {
      $('call-sub').textContent = sub;
    }
  }

  /** L'île porte un appel sortant ou en cours quand son écran est quitté ; toucher l'île y ramène. */
  function islandCall() {
    return call.view !== null && !call.shown && call.view.phase !== 'INCOMING';
  }

  function paintIsland() {
    var on = islandCall();
    $('island').classList.toggle('call', on);
    var t = !on ? '' : call.view.phase === 'ACTIVE' ? duration(callSeconds()) : '…';
    if ($('isl-time').textContent !== t) {
      $('isl-time').textContent = t;
    }
  }

  function tickCall() {
    if (call.view && call.view.phase === 'ACTIVE') {
      if (call.shown && !call.ending) {
        paintCallSub();
      }
      paintIsland();
    }
  }

  function stopEnding() {
    clearTimeout(call.endTimer);
    call.endTimer = null;
    call.ending = null;
  }

  /** Un état d'appel du serveur (ou null). */
  function onCall(raw) {
    var v = cleanCall(raw);
    var before = call.view;
    clearTimeout(call.toggleTimer);
    if (v.phase !== 'NONE') {
      var fresh = before === null || before.id !== v.id;
      stopEnding();
      call.view = v;
      call.base = v.seconds;
      call.at = performance.now();
      // Un nouvel appel, ou un appel qui sonne chez nous, prend l'écran ; un appel quitté reste dans l'île.
      if (fresh || v.phase === 'INCOMING') {
        call.shown = true;
        closeForm();
      }
      if (fresh) {
        closeAlert(); // une alerte resterait au-dessus de l'appel et prendrait ses touchers
      }
      call.dialAt = 0;
      paintCall();
      if (v.message) {
        toast(v.message); // la réponse à un geste fait pendant l'appel (« Numéro invalide »…)
      }
      scheduleLayout(fresh ? undefined : 150);
      return;
    }
    call.view = null;
    var dialing = call.dialAt > 0 && performance.now() - call.dialAt < DIAL_WAIT_MS;
    if (v.message && (before !== null || dialing)) {
      // La fin d'un appel (ou l'échec d'un appel composé ici) : le message reste environ deux secondes.
      stopEnding();
      call.ending = before !== null
        ? { name: before.name, number: before.number, detail: before.detail, message: v.message }
        : { name: nameOf(call.dialed), number: call.dialed, detail: '', message: v.message };
      call.shown = true;
      call.dialAt = 0;
      call.endTimer = setTimeout(function () {
        call.ending = null;
        call.shown = false;
        paintCall();
        scheduleLayout();
      }, ENDING_MS);
    } else {
      if (!call.ending) {
        call.shown = false;
      }
      if (v.message) {
        toast(v.message); // un refus du carnet (« Carnet plein », « Nom invalide »…)
      }
    }
    paintCall();
    scheduleLayout();
  }

  function nameOf(number) {
    for (var i = 0; i < tel.contacts.length; i++) {
      if (tel.contacts[i].number === number) {
        return tel.contacts[i].name;
      }
    }
    return '';
  }

  function dial(number) {
    number = digitsOnly(number);
    if (number && call.view !== null) {
      // Déjà en appel : le toucher ramène à son écran et le dit, rien n'est composé.
      backToCall();
      toast(CALL_TEXTS.IN_CALL);
      return;
    }
    if (!number || (call.dialAt > 0 && performance.now() - call.dialAt < 1000)) {
      return;
    }
    call.dialed = number;
    call.dialAt = performance.now();
    send({ a: 'callDial', number: number });
  }

  /** Quitte l'écran d'un appel sortant ou en cours : l'île le garde. Un appel qui sonne chez nous ne se quitte pas. */
  function leaveCall() {
    if (!call.shown || !call.view || call.view.phase === 'INCOMING' || call.ending) {
      return;
    }
    call.shown = false;
    paintCall();
    scheduleLayout();
  }

  function backToCall() {
    if (!islandCall()) {
      return;
    }
    call.shown = true;
    paintCall();
    scheduleLayout();
  }

  /** Silence ou haut-parleur : la réponse se voit tout de suite, l'état suivant du serveur fait foi. */
  function toggleCall(which) {
    var v = call.view;
    if (!v || !state.view || state.view.lock !== 'UNLOCKED') {
      return;
    }
    var on = which === 'mute' ? !v.muted : !v.speaker;
    $(which === 'mute' ? 'call-mute' : 'call-speaker').classList.toggle('on', on);
    send({ a: which === 'mute' ? 'callMute' : 'callSpeaker', on: on });
    clearTimeout(call.toggleTimer);
    call.toggleTimer = setTimeout(function () { paintCall(); }, PENDING_MS);
  }

  /** Lot T4, tache 9 : allumer ou couper sa camera ; la reponse se voit tout de suite, l'etat suivant du serveur fait foi. */
  function toggleCamera() {
    var v = call.view;
    if (!v || v.phase !== 'ACTIVE' || !state.view || state.view.lock !== 'UNLOCKED') {
      return;
    }
    var on = !v.cameraMine;
    $('call-camera').classList.toggle('on', on);
    send({ a: 'callCamera', on: on });
    clearTimeout(call.toggleTimer);
    call.toggleTimer = setTimeout(function () { paintCall(); }, PENDING_MS);
  }

  /**
   * « Caméra : voir le monde » : un réglage de ce client (Java le garde dans un fichier de config, jamais au serveur). La
   * page montre le choix tout de suite ; l'état suivant que Java renvoie fait foi.
   */
  function toggleWorld() {
    var v = call.view;
    if (!v || v.phase !== 'ACTIVE' || !v.cameraMine || !v.worldAllowed || !state.view || state.view.lock !== 'UNLOCKED') {
      return;
    }
    var on = !v.world;
    $('call-world').classList.toggle('on', on);
    send({ a: 'callWorld', on: on });
  }

  /** « FaceTime » depuis un contact : un appel comme un autre, la camera de l'appelant s'allume au decroche. */
  function faceTime(number) {
    number = digitsOnly(number);
    if (number && call.view !== null) {
      backToCall();
      toast(CALL_TEXTS.IN_CALL);
      return;
    }
    if (!number || (call.dialAt > 0 && performance.now() - call.dialAt < 1000)) {
      return;
    }
    call.dialed = number;
    call.dialAt = performance.now();
    send({ a: 'callFaceTime', number: number });
  }

  function callTap(t) {
    var v = call.view;
    if (tel.form) {
      formTap(t);
      return;
    }
    if (call.ending || !v) {
      return;
    }
    if (t.closest('#call-add') && phoneEl.classList.contains('call-unknown')) {
      openForm(false, v.number, '');
    } else if (t.closest('#call-answer') && v.phase === 'INCOMING') {
      send({ a: 'callAnswer' });
    } else if (t.closest('#call-decline') && v.phase === 'INCOMING') {
      send({ a: 'callDecline' });
    } else if (t.closest('#call-hangup') && v.phase !== 'INCOMING') {
      send({ a: 'callHangup' });
    } else if (t.closest('#call-camera')) {
      toggleCamera();
    } else if (t.closest('#call-world')) {
      toggleWorld();
    } else if (t.closest('#call-mute')) {
      toggleCall('mute');
    } else if (t.closest('#call-speaker')) {
      toggleCall('speaker');
    } else if (t.closest('#home-bar')) {
      leaveCall();
    }
  }

  function callRects(add) {
    if (tel.form) {
      formRects(add);
      return;
    }
    if (call.ending || !call.view) {
      return;
    }
    if (phoneEl.classList.contains('call-unknown')) {
      add('call-add');
    }
    if (call.view.phase === 'INCOMING') {
      add('call-decline');
      add('call-answer');
      return;
    }
    if (state.view && state.view.lock === 'UNLOCKED') {
      add('call-mute');
      add('call-speaker');
      add('call-camera');
      if (phoneEl.classList.contains('call-world-on')) {
        add('call-world');
      }
    }
    if (phoneEl.classList.contains('call-face-on')) {
      add('facetime-view');
    }
    add('call-hangup');
    add('home-bar');
  }

  // ------------------------------------------------------------------------------------------- Application Téléphone

  function cleanShare(raw) {
    raw = raw && typeof raw === 'object' ? raw : {};
    var out = { rows: [], message: text(raw.message, 200) };
    var list = Array.isArray(raw.rows) ? raw.rows : [];
    for (var i = 0; i < list.length && out.rows.length < SHARE_ROWS; i++) {
      var r = list[i];
      if (r && typeof r === 'object' && integer(r.id, 0, 2147483647)) {
        out.rows.push({ id: r.id, name: text(r.name, MAX_TEXT) });
      }
    }
    return out;
  }

  function openShare() {
    if (!tel.open || share.open) {
      return;
    }
    share.open = true;
    share.rows = null;
    share.sent = {};
    $('share-scroll').scrollTop = 0;
    $('share-msg').classList.remove('show');
    paintShare();
    phoneEl.classList.add('share-open');
    send({ a: 'shareScan' });
    share.timer = setInterval(function () {
      if (share.open) {
        send({ a: 'shareScan' });
      }
    }, SHARE_SCAN_MS);
    scheduleLayout();
  }

  function closeShare() {
    if (!share.open) {
      return;
    }
    share.open = false;
    clearInterval(share.timer);
    share.timer = null;
    phoneEl.classList.remove('share-open');
    scheduleLayout();
  }

  function paintShare() {
    var v = state.view;
    var number = v && v.net ? v.net.number : '';
    $('share-number').textContent = number || 'Aucune carte SIM active';
    $('share-name').textContent = v && v.ownerName ? 'Téléphone de ' + v.ownerName : '';
    var box = $('share-list');
    clearBox(box);
    if (share.rows === null) {
      box.appendChild(el('div', 'share-empty', 'Recherche…'));
      return;
    }
    if (share.rows.length === 0) {
      // Sans carte active, le serveur ne liste personne : ne pas dire que personne n'est là.
      var active = v && v.net && v.net.sim === 'ACTIVE';
      box.appendChild(el('div', 'share-empty', active ? 'Personne à proximité' : 'Carte SIM active requise'));
      return;
    }
    for (var i = 0; i < share.rows.length; i++) {
      var r = share.rows[i];
      var person = el('div', 'share-person');
      person.id = 'share-' + r.id;
      person.setAttribute('data-share', String(r.id));
      var avatar = el('div', 'share-avatar');
      paintAvatar(avatar, r.name);
      person.appendChild(avatar);
      person.appendChild(el('div', 'share-pname', r.name));
      var st = share.sent[r.id];
      person.appendChild(el('div', 'share-state', st === 'sending' ? 'Envoi…' : ''));
      box.appendChild(person);
    }
  }

  function shareMessage(message) {
    if (!message) {
      return;
    }
    $('share-msg').textContent = message;
    $('share-msg').classList.add('show');
    clearTimeout(share.msgTimer);
    share.msgTimer = setTimeout(function () { $('share-msg').classList.remove('show'); }, SHARE_MSG_MS);
  }

  /** Java appelle window.phone.share(liste) : la liste du serveur, et le mot du dernier envoi. */
  function onShare(raw) {
    var d = cleanShare(raw);
    if (!share.open) {
      return;
    }
    share.rows = d.rows;
    if (d.message) {
      // Un mot répond à l'envoi : l'attente s'arrête ; ce qu'il en est (envoyé, en attente, patientez…), le mot le dit.
      share.sent = {};
    }
    paintShare();
    shareMessage(d.message);
    scheduleLayout(150);
  }

  function shareTap(t) {
    if (t.closest('#share-close') || t.closest('#home-bar')) {
      closeShare();
      return;
    }
    var person = t.closest('[data-share]');
    if (!person) {
      return;
    }
    var id = Number(person.getAttribute('data-share'));
    if (!integer(id, 0, 2147483647)) {
      return;
    }
    share.sent[id] = 'sending';
    paintShare();
    send({ a: 'shareSend', to: id });
    // Geste ignoré par le serveur (trop rapproché) : la page n'attend pas sans fin.
    setTimeout(function () {
      if (share.open && share.sent[id] === 'sending') {
        delete share.sent[id];
        paintShare();
      }
    }, PENDING_MS);
  }

  function shareRects(add) {
    add('share-close');
    var sc = $('share-scroll').getBoundingClientRect();
    var clip = { left: sc.left, top: sc.top, right: sc.right, bottom: sc.bottom };
    var people = $('share-list').querySelectorAll('[data-share]');
    for (var i = 0; i < people.length; i++) {
      add(people[i].id, clip);
    }
  }

  function directory(raw) {
    var d = cleanDirectory(raw);
    tel.contacts = d.contacts;
    tel.recents = d.recents;
    tel.loaded = true;
    if (tel.open) {
      paintTel();
      scheduleLayout(150);
    }
    if (msgs.newOpen) {
      paintNForm();
      scheduleLayout(150);
    }
  }

  function openTel() {
    if (state.screen !== 'home' || tel.open || ant.open || !state.view || state.view.lock !== 'UNLOCKED') {
      return;
    }
    var icon = $('app-phone').querySelector('.app-icon').getBoundingClientRect();
    var box = phoneEl.getBoundingClientRect();
    $('tel').style.transformOrigin =
      Math.round(icon.left - box.left + icon.width / 2) + 'px ' + Math.round(icon.top - box.top + icon.height / 2) + 'px';
    tel.open = true;
    tel.loaded = false;
    tel.digits = '';
    $('tel-scroll').scrollTop = 0;
    paintTel();
    phoneEl.classList.add('tel-open');
    paintChrome();
    send({ a: 'phoneApp' }); // le carnet, à chaque ouverture
    scheduleLayout();
  }

  function closeTel() {
    if (!tel.open) {
      return;
    }
    closeShare();
    closeForm();
    tel.open = false;
    phoneEl.classList.remove('tel-open');
    paintChrome();
    scheduleLayout();
  }

  function telTab(tab) {
    if (TEL_TABS.indexOf(tab) < 0 || tab === tel.tab) {
      return;
    }
    tel.tab = tab;
    $('tel-scroll').scrollTop = 0;
    paintTel();
    scheduleLayout(150);
  }

  /** L'instant d'un récent, à l'heure locale du serveur : l'heure aujourd'hui, « Hier », le jour, puis la date. */
  function recentWhen(at) {
    if (!at || !state.view) {
      return '';
    }
    var off = state.view.zoneOffsetSeconds * 1000;
    var d = new Date(at + off);
    var dayMs = 86400000;
    var today = Math.floor(nowLocal() / dayMs);
    var day = Math.floor((at + off) / dayMs);
    if (day === today) {
      return two(d.getUTCHours()) + ':' + two(d.getUTCMinutes());
    }
    if (day === today - 1) {
      return 'Hier';
    }
    if (day > today - 7 && day < today) {
      var name = DAYS[d.getUTCDay()];
      return name.charAt(0).toUpperCase() + name.slice(1);
    }
    return two(d.getUTCDate()) + '/' + two(d.getUTCMonth() + 1);
  }

  function telRow(id, name, sub) {
    var r = el('div', 'row tel-row');
    r.id = id;
    var stack = el('div', 'stack');
    stack.appendChild(el('span', 'tel-name', name));
    if (sub) {
      stack.appendChild(el('span', 'tel-sub', sub));
    }
    r.appendChild(stack);
    return r;
  }

  function paintTel() {
    for (var t = 0; t < TEL_TABS.length; t++) {
      phoneEl.classList.toggle('tel-' + TEL_TABS[t], tel.tab === TEL_TABS[t]);
    }
    phoneEl.classList.toggle('tel-waiting', !tel.loaded && tel.tab !== 'keypad');
    $('tel-title').textContent = TEL_TITLES[tel.tab];
    var i;
    var box = $('tel-recent-list');
    clearBox(box);
    if (tel.recents.length === 0) {
      box.appendChild(emptyRow('Aucun appel récent'));
    }
    for (i = 0; i < tel.recents.length; i++) {
      var r = tel.recents[i];
      var sub = KIND_TEXT[r.kind] + (r.kind !== 'MISSED' && r.seconds > 0 ? ' · ' + duration(r.seconds) : '');
      var row = telRow('recent-' + i, r.name || formatNumber(r.number), sub);
      row.classList.toggle('missed', r.kind === 'MISSED');
      var kind = el('span', 'tel-kind');
      if (r.kind === 'OUTGOING') {
        kind.appendChild(icon('tpl-out'));
      }
      row.insertBefore(kind, row.firstChild);
      row.appendChild(el('span', 'tel-when', recentWhen(r.at)));
      row.setAttribute('data-call', r.number);
      box.appendChild(row);
    }
    box = $('tel-contact-list');
    clearBox(box);
    if (tel.contacts.length === 0) {
      box.appendChild(emptyRow('Aucun contact'));
    }
    for (i = 0; i < tel.contacts.length; i++) {
      var c = tel.contacts[i];
      var crow = telRow('contact-' + i, c.name || formatNumber(c.number), formatNumber(c.number));
      crow.setAttribute('data-call', c.number);
      var info = el('span', 'tel-info');
      info.id = 'contact-info-' + i;
      info.setAttribute('data-edit', String(i));
      info.appendChild(icon('tpl-info'));
      var fcam = el('span', 'tel-fcam');
      fcam.id = 'contact-facetime-' + i;
      fcam.setAttribute('data-facetime', c.number);
      fcam.appendChild(icon('tpl-cam'));
      crow.appendChild(fcam);
      crow.appendChild(info);
      box.appendChild(crow);
    }
    paintDial();
  }

  function paintDial() {
    $('dial-number').textContent = formatNumber(tel.digits);
    phoneEl.classList.toggle('dial-some', tel.digits.length > 0);
  }

  function dialKey(k) {
    if (k === 'back') {
      tel.digits = tel.digits.slice(0, -1);
    } else if (/^[0-9]$/.test(k) && tel.digits.length < DIAL_MAX) {
      tel.digits += k;
    }
    paintDial();
    scheduleLayout(150);
  }

  /** Le bouton vert du clavier ; sans chiffre, il rappelle le dernier numéro composé (comme un vrai téléphone). */
  function dialCall() {
    if (call.view !== null) {
      // Déjà en appel, champ vide compris : ramène à l'écran d'appel au lieu de remettre le dernier numéro.
      backToCall();
      toast(CALL_TEXTS.IN_CALL);
      return;
    }
    if (tel.digits) {
      dial(tel.digits);
      return;
    }
    for (var i = 0; i < tel.recents.length; i++) {
      if (tel.recents[i].kind === 'OUTGOING') {
        tel.digits = tel.recents[i].number;
        paintDial();
        scheduleLayout(150);
        return;
      }
    }
  }

  // La feuille d'un contact.

  function openForm(edit, number, name) {
    tel.form = { edit: edit, number: number };
    $('cform-title').textContent = edit ? 'Modifier le contact' : 'Nouveau contact';
    $('cform-name').value = name || '';
    $('cform-number').value = formatNumber(number || '');
    $('cform-number').readOnly = edit;
    $('cform-delete-group').classList.toggle('gone', !edit);
    paintAvatar($('cform-avatar'), name || '');
    phoneEl.classList.add('cform-open');
    scheduleLayout();
  }

  function closeForm() {
    if (!tel.form) {
      return;
    }
    tel.form = null;
    var focused = document.activeElement;
    if (focused && focused.blur) {
      focused.blur();
    }
    phoneEl.classList.remove('cform-open');
    scheduleLayout();
  }

  /** « OK » : le nom (rogné) et le numéro (sans espaces) partent ; le serveur nettoie, juge et renvoie le carnet. */
  function saveForm() {
    var f = tel.form;
    if (!f) {
      return;
    }
    var name = $('cform-name').value.trim().slice(0, MAX_TEXT);
    var number = f.edit ? f.number : $('cform-number').value.replace(/[\s-]+/g, '');
    if (!DIGITS_RE.test(number)) {
      toast(CALL_TEXTS.BAD_NUMBER);
      return;
    }
    if (!name) {
      toast(CALL_TEXTS.BAD_NAME);
      return;
    }
    send({ a: 'contactSave', number: number, name: name });
    // Un numéro 555 pour un nom déjà au carnet sous un ancien 06 : l'ancien numéro (carte SIM disparue) est retiré.
    if (/^555/.test(number)) {
      for (var i = 0; i < tel.contacts.length; i++) {
        var old = tel.contacts[i];
        if (/^06/.test(old.number) && old.name.toLowerCase() === name.toLowerCase()) {
          send({ a: 'contactRemove', number: old.number });
        }
      }
    }
    closeForm();
  }

  function removeFromForm() {
    var f = tel.form;
    if (!f || !f.edit) {
      return;
    }
    var number = f.number;
    var name = $('cform-name').value.trim() || formatNumber(number);
    showAlert('Supprimer le contact ?', name + ' sera retiré du carnet de cette carte SIM.',
      [{ label: 'Annuler', strong: false, run: null },
        { label: 'Supprimer', danger: true, run: function () {
          send({ a: 'contactRemove', number: number });
          closeForm();
        } }]);
  }

  /** Un clic sur la feuille d'un contact. */
  function formTap(t) {
    if (t.closest('#cform-cancel')) {
      closeForm();
    } else if (t.closest('#cform-save')) {
      saveForm();
    } else if (t.closest('#cform-delete')) {
      removeFromForm();
    } else if (!t.closest('input')) {
      var focused = document.activeElement;
      if (focused && focused.tagName === 'INPUT' && focused.blur) {
        focused.blur();
      }
    }
  }

  function telTap(t) {
    if (share.open) {
      shareTap(t);
      return;
    }
    if (t.closest('#contact-share')) {
      openShare();
      return;
    }
    if (tel.form) {
      formTap(t);
      return;
    }
    if (t.closest('#tel-close') || t.closest('#home-bar')) {
      closeTel();
      return;
    }
    var tab = t.closest('[data-tel]');
    if (tab) {
      telTab(tab.getAttribute('data-tel'));
      return;
    }
    if (t.closest('#contact-add')) {
      openForm(false, '', '');
      return;
    }
    var face = t.closest('[data-facetime]');
    if (face) {
      faceTime(face.getAttribute('data-facetime'));
      return;
    }
    var edit = t.closest('[data-edit]');
    if (edit) {
      var c = tel.contacts[Number(edit.getAttribute('data-edit'))];
      if (c) {
        openForm(true, c.number, c.name);
      }
      return;
    }
    var row = t.closest('[data-call]');
    if (row) {
      dial(row.getAttribute('data-call'));
      return;
    }
    var key = t.closest('.dkey');
    if (key && key.hasAttribute('data-d')) {
      flash(key);
      dialKey(key.getAttribute('data-d'));
      return;
    }
    if (t.closest('#dial-back')) {
      dialKey('back');
      return;
    }
    if (t.closest('#dial-call')) {
      dialCall();
      return;
    }
    if (t.closest('#dial-add') && tel.digits) {
      openForm(false, tel.digits, '');
    }
  }

  /**
   * Les touches quand l'application a la main. Feuille d'un contact ouverte : Entrée la valide, depuis un champ de saisie
   * aussi. Sinon, hors d'un champ de saisie, sur le clavier : les chiffres, Retour arrière, Entrée (appeler). Une touche
   * maintenue (repeat) ne valide ni n'appelle une seconde fois.
   */
  function telKey(e) {
    if (!tel.open || share.open || call.shown || phoneEl.classList.contains('alert-open')) {
      return false;
    }
    var c = e.keyCode || e.which || 0;
    var enter = e.key === 'Enter' || c === 13;
    if (tel.form) {
      if (!enter || e.repeat) {
        return false;
      }
      e.preventDefault();
      saveForm();
      return true;
    }
    var focused = document.activeElement;
    if (focused && focused.tagName === 'INPUT') {
      return false;
    }
    if (tel.tab !== 'keypad') {
      return false;
    }
    var k = keyOf(e);
    if (k === null && enter) {
      e.preventDefault();
      if (!e.repeat) {
        dialCall();
      }
      return true;
    }
    if (k === null) {
      return false;
    }
    e.preventDefault();
    var key = $(k === 'back' ? 'dial-back' : 'dial-' + k);
    if (key && k !== 'back') {
      flash(key);
    }
    dialKey(k);
    return true;
  }

  /** La zone visible de la liste de l'application Téléphone. */
  function clip0() {
    var sc = $('tel-scroll').getBoundingClientRect();
    return { left: sc.left, top: sc.top, right: sc.right, bottom: sc.bottom };
  }

  /** Les zones de la feuille d'un contact (ouverte depuis le carnet ou depuis l'écran d'appel). */
  function formRects(add) {
    add('cform-cancel');
    add('cform-save');
    add('cform-name');
    if (!tel.form.edit) {
      add('cform-number');
    } else {
      add('cform-delete');
    }
  }

  function telRects(add) {
    if (tel.form) {
      formRects(add);
      return;
    }
    add('tel-close');
    for (var i = 0; i < TEL_TABS.length; i++) {
      add('tel-tab-' + TEL_TABS[i]);
    }
    if (tel.tab === 'keypad') {
      for (var d = 0; d <= 9; d++) {
        add('dial-' + d);
      }
      add('dial-call');
      if (tel.digits) {
        add('dial-back');
        add('dial-add');
      }
      return;
    }
    if (tel.tab === 'contacts') {
      add('contact-add');
      if (tel.loaded) {
        add('contact-share', clip0());
      }
    }
    if (!tel.loaded) {
      return;
    }
    var sc = $('tel-scroll').getBoundingClientRect();
    var clip = { left: sc.left, top: sc.top, right: sc.right, bottom: sc.bottom };
    var rows = $('tel-' + tel.tab).querySelectorAll('[id^="recent-"], [id^="contact-"]');
    for (var k = 0; k < rows.length; k++) {
      add(rows[k].id, clip);
    }
  }

  // ------------------------------------------------------------------------------------------- Applications de l’App Store (T5, tâche 12)

  // Voir l'en-tête du fichier pour le contrat. Le magasin est sur chaque téléphone ; les applis qu'il installe ne sont à
  // l'accueil que si la vue les dit installées. Le serveur fait foi : la page ne juge ni un prix, ni un achat, ni le
  // réseau. Tout texte venu du jeu ou d'un joueur est posé comme du texte.
  var MI_WAIT_MS = 4000; // sans réponse (geste trop rapproché ignoré par le serveur), la page le dit
  var MI_SILENT = 'Pas de réponse : réessaie.';
  var MI_APPS = { annonces: 'ads', carte: 'map', notes: 'notes', mairie: 'town' }; // l'identifiant de l'appli, le nom de sa page
  var MI_ISSUES = {
    UNKNOWN: 'Cette appli n’est plus en vente.',
    PRICE_CHANGED: 'Le prix a changé.',
    NOT_ENOUGH: 'Pas assez de pièces.',
    NO_ROOM_FOR_CHANGE: 'Pas de place pour la monnaie : libère une case.',
    NO_NETWORK: 'Pas de réseau.',
    TOO_FAST: 'Trop de gestes à la suite : attends un peu.',
    NO_SESSION: 'Le téléphone n’est plus ouvert.',
    LOCKED: 'Le téléphone est verrouillé.',
    NO_BATTERY: 'La batterie est vide.',
    UNKNOWN_APP: 'Cette appli n’est pas installée.',
    INVALID: 'Ce n’est pas permis.',
    NOT_FOUND: 'Introuvable : cela n’existe plus.',
    NO_NUMBER: 'Pas de carte SIM utilisable.',
    LIMIT: 'La limite est atteinte.',
    SERVER_FULL: 'Il n’y a plus de place.'
  };
  var mi = {
    mayorApp: false, // l'appli Mairie de ce téléphone est celle du maire
    open: '', // '' ou le nom de la page ouverte ('store', 'notes', 'ads', 'map', 'town')
    installed: [], // les identifiants des applis installées, d'après la vue
    reach: null // le dernier état du réseau vu dans la vue
  };
  var miPages = {}; // nom de page -> { enter, leave, forget, reach, rects, tap, state, key }

  function cleanApps(list) {
    var out = [];
    list = Array.isArray(list) ? list : [];
    for (var i = 0; i < list.length; i++) {
      if (typeof list[i] === 'string' && Object.prototype.hasOwnProperty.call(MI_APPS, list[i]) && out.indexOf(list[i]) < 0) {
        out.push(list[i]);
      }
    }
    return out;
  }

  function miHas(page) {
    return mi.installed.some(function (id) { return MI_APPS[id] === page; });
  }

  function miClass(page, name, on) {
    $('mi-' + page).classList.toggle('is-' + name, on);
  }

  /** Le minuteur d'une réponse attendue : un seul par nom. */
  function miExpect(box, name, run) {
    miDone(box, name);
    box[name] = setTimeout(function () {
      box[name] = null;
      run();
    }, MI_WAIT_MS);
  }

  function miDone(box, name) {
    clearTimeout(box[name]);
    box[name] = null;
  }

  function openMini(page) {
    if (!miPages[page] || state.screen !== 'home' || mi.open || oms.open || ecs.open || phs.open || msgs.open || tel.open
      || ant.open || !state.view || state.view.lock !== 'UNLOCKED' || (page !== 'store' && !miHas(page))) {
      return;
    }
    var icon = $('app-' + page).querySelector('.app-icon').getBoundingClientRect();
    var box = phoneEl.getBoundingClientRect();
    $('mi-' + page).style.transformOrigin =
      Math.round(icon.left - box.left + icon.width / 2) + 'px ' + Math.round(icon.top - box.top + icon.height / 2) + 'px';
    mi.open = page;
    miPages[page].enter();
    $('mi-' + page).classList.add('on');
    phoneEl.classList.add('mi-open');
    paintChrome();
    scheduleLayout();
  }

  function closeMini() {
    if (!mi.open) {
      return;
    }
    var section = $('mi-' + mi.open);
    if (document.activeElement && section.contains(document.activeElement)) {
      document.activeElement.blur();
    }
    miPages[mi.open].leave();
    section.classList.remove('on');
    mi.open = '';
    phoneEl.classList.remove('mi-open');
    paintChrome();
    scheduleLayout();
  }

  /** Une nouvelle session : tout est oublié, saisies comprises. */
  function forgetMinis() {
    mi.reach = null;
    for (var page in miPages) {
      miPages[page].forget();
    }
  }

  /** La vue du jeu : les icônes installées ; une appli désinstallée se ferme ; le réseau qui change se redemande. */
  function miView(v) {
    var changedApps = mi.installed.join() !== v.apps.join() || mi.mayorApp !== v.mayorApp;
    var changedGrade = mi.mayorApp !== v.mayorApp;
    mi.installed = v.apps;
    mi.mayorApp = v.mayorApp;
    for (var id in MI_APPS) {
      $('app-' + MI_APPS[id]).classList.toggle('gone', v.apps.indexOf(id) < 0);
    }
    var reach = v.lock !== 'UNLOCKED' ? null : v.airplane ? 'plane' : v.net && v.net.bars > 0 ? 'on' : 'none';
    var changed = mi.reach !== null && reach !== null && reach !== mi.reach;
    mi.reach = reach;
    if (!mi.open) {
      return;
    }
    if (mi.open !== 'store' && !miHas(mi.open)) {
      closeMini();
      return;
    }
    if (changed) {
      miPages[mi.open].reach();
    }
    if (changedApps && mi.open === 'store') {
      paintStore();
    }
    if (changedGrade && !changed && mi.open === 'town') {
      miPages.town.reach(); // nommé ou démis : les droits affichés changent
    }
  }

  function miPageOf(raw) {
    var k = raw.kind;
    if (k === 'OUTCOME') {
      var a = String(raw.action);
      return a === 'BUY' || a === 'UNINSTALL' ? 'store' : a.indexOf('ADS_') === 0 ? 'ads'
        : a.indexOf('NOTES_') === 0 ? 'notes' : '';
    }
    return k === 'CATALOGUE' ? 'store' : k === 'ADS' || k === 'CONTACT' ? 'ads' : k === 'MAP' ? 'map'
      : k === 'NOTES' || k === 'NOTE' || k === 'NOTE_DRAFT' ? 'notes' : '';
  }

  /** Java appelle window.phone.store(objet) : voir l'en-tête du fichier. */
  function onStore(raw) {
    if (!raw || typeof raw !== 'object' || typeof raw.kind !== 'string') {
      return;
    }
    var page = miPageOf(raw);
    if (Object.prototype.hasOwnProperty.call(miPages, page)) {
      miPages[page].state(raw);
      scheduleLayout(150);
    }
  }

  function miRects(add) {
    miPages[mi.open].rects(add);
    add('home-bar');
  }

  function miTap(t) {
    if (t.closest('#home-bar')) {
      closeMini();
      return;
    }
    miPages[mi.open].tap(t);
  }

  function miKey(e) {
    return !!mi.open && !!miPages[mi.open].key && miPages[mi.open].key(e);
  }

  /** La boîte visible de la zone qui défile d'une page : rien d'autre ne se touche dedans. */
  function miClip(page) {
    var r = $('mi-' + page).querySelector('.mi-body').getBoundingClientRect();
    return { left: r.left, top: r.top, right: r.right, bottom: r.bottom };
  }

  // --- Le magasin ---

  var STORE_NAMES = { annonces: 'Annonces', carte: 'Carte', notes: 'Notes', mairie: 'Mairie' };
  var STORE_DESCS = {
    annonces: 'Les petites annonces de l’île',
    carte: 'Les antennes captées par ce téléphone',
    notes: 'Tes notes, gardées avec ce téléphone',
    mairie: 'Les taxes, les annonces et le registre de la ville'
  };
  var STORE_BAR_MS = 1000; // la barre du téléchargement ; rien d'autre n'en dépend
  var sts = {
    apps: [], // [{app, price, priceText, installed, owned}], tels que le serveur les a donnés
    loaded: false,
    off: false,
    error: '',
    busy: null, // {app, what: 'buy'|'del', at, got, done}
    wait: null,
    bar: null
  };

  function cleanCatalogue(list) {
    var out = [];
    list = Array.isArray(list) ? list : [];
    for (var i = 0; i < list.length && out.length < 16; i++) {
      var a = list[i];
      if (a && Object.prototype.hasOwnProperty.call(MI_APPS, a.app) && finite(a.price) && a.price >= 0) {
        out.push({ app: a.app, price: a.price, priceText: typeof a.priceText === 'string' ? a.priceText.slice(0, 96) : '',
          installed: a.installed === true, owned: a.owned === true, retired: false });
      }
    }
    return out;
  }

  /**
   * Ce que le magasin montre : le catalogue, et les applis installées qu'il ne liste pas (on peut les ôter). Sans
   * catalogue frais (pas de réseau, silence du serveur, pas encore reçu), ce qui est installé vient de la vue, et rien
   * n'est dit retiré de la vente.
   */
  function storeItems() {
    var fresh = sts.loaded && !sts.off && !sts.error;
    var items = sts.apps.map(function (a) {
      return fresh ? a : { app: a.app, price: a.price, priceText: a.priceText, installed: mi.installed.indexOf(a.app) >= 0,
        owned: a.owned || a.installed, retired: false };
    });
    mi.installed.forEach(function (id) {
      if (!items.some(function (a) { return a.app === id; })) {
        items.push({ app: id, price: 0, priceText: '', installed: true, owned: true,
          retired: fresh && !(id === 'mairie' && mi.mayorApp) }); // celle du maire, jamais mise en vente : pas retirée
      }
    });
    return items;
  }

  function storeItem(app) {
    var items = storeItems();
    for (var i = 0; i < items.length; i++) {
      if (items[i].app === app) {
        return items[i];
      }
    }
    return null;
  }

  function askCatalogue() {
    send({ a: 'storeCatalogue' });
    miExpect(sts, 'wait', function () {
      if (sts.busy && sts.busy.done) {
        sts.busy = null;
      }
      sts.error = MI_SILENT;
      paintStore();
    });
  }

  function storeButton(box, app, kind, label, cls) {
    var b = el('span', cls, label);
    b.id = 'store-' + kind + '-' + app;
    box.appendChild(b);
  }

  function storeRow(item) {
    var row = el('div', item.installed ? 'store-row' : 'store-row away'); // sans réseau, seule une appli absente grise
    var ico = el('div', 'store-ico');
    ico.appendChild($('app-' + MI_APPS[item.app]).querySelector('.app-icon').cloneNode(true));
    row.appendChild(ico);
    var words = el('div', 'store-words');
    words.appendChild(el('div', 'store-name', STORE_NAMES[item.app]));
    words.appendChild(el('div', 'store-desc', STORE_DESCS[item.app]));
    words.appendChild(el('div', 'store-price', item.retired ? 'Installée, retirée de la vente'
      : item.installed ? 'Installée' : item.owned ? 'Déjà achetée : gratuite' : item.price === 0 ? 'Gratuite' : item.priceText));
    row.appendChild(words);
    var side = el('div', 'store-side');
    var busy = sts.busy && sts.busy.app === item.app ? sts.busy : null;
    if (busy && busy.what === 'buy') {
      storeButton(side, item.app, 'get', '…', 'store-btn busy'); // la boîte reste : un second toucher ne fait rien
    } else if (item.installed) {
      storeButton(side, item.app, 'open', 'Ouvrir', 'store-btn');
      if (item.app === 'mairie' && mi.mayorApp) {
        side.appendChild(el('span', 'store-kept', 'Avec le grade')); // posée d'office : elle ne s'ôte pas
      } else {
        storeButton(side, item.app, 'del', 'Désinstaller', 'store-del' + (busy ? ' busy' : ''));
      }
    } else {
      storeButton(side, item.app, 'get', item.owned ? 'Installer' : 'Obtenir', 'store-btn');
    }
    row.appendChild(side);
    if (busy && busy.what === 'buy') {
      var bar = el('div', 'store-bar');
      var fill = el('i');
      fill.style.animationDelay = '-' + Math.round(performance.now() - busy.at) + 'ms'; // repeinte, elle ne repart pas
      bar.appendChild(fill);
      row.appendChild(bar);
    }
    return row;
  }

  function paintStore() {
    var items = storeItems();
    miClass('store', 'wait', !sts.loaded && !sts.error);
    miClass('store', 'off', sts.off);
    miClass('store', 'empty', sts.loaded && !sts.off && !sts.error && items.length === 0);
    setText('store-error', sts.error);
    var box = $('store-list');
    clearBox(box);
    items.forEach(function (item) { box.appendChild(storeRow(item)); });
    scheduleLayout(150);
  }

  function storeSend(app, what, message) {
    sts.busy = { app: app, what: what, at: performance.now(), got: false, done: false };
    sts.error = '';
    send(message);
    miExpect(sts, 'wait', function () {
      sts.busy = null;
      toast(MI_SILENT);
      askCatalogue();
      paintStore();
    });
    paintStore();
  }

  function storeBuy(app) {
    var item = storeItem(app);
    if (sts.busy || !item || item.installed) {
      return; // un achat est en route : le second toucher ne part pas
    }
    storeSend(app, 'buy', { a: 'storeBuy', app: app, price: item.price });
  }

  function storeRemove(app) {
    if (sts.busy) {
      return;
    }
    showAlert('Désinstaller ' + STORE_NAMES[app] + ' ?',
      'Ses données restent avec ce téléphone, et la réinstaller est gratuit.', [
        { label: 'Annuler', run: null },
        { label: 'Désinstaller', danger: true, run: function () {
          if (mi.open === 'store' && !sts.busy) {
            storeSend(app, 'del', { a: 'storeRemove', app: app });
          }
        } }
      ]);
  }

  function storeOutcome(raw) {
    var busy = sts.busy;
    if (!busy || busy.got || busy.app !== raw.app) {
      return;
    }
    busy.got = true;
    miDone(sts, 'wait');
    if (raw.issue === 'OK' || raw.issue === 'ALREADY') {
      // La barre finit sa seconde, puis le serveur redit ce qui est installé.
      var rest = busy.what === 'buy' ? Math.max(0, STORE_BAR_MS - (performance.now() - busy.at)) : 0;
      sts.bar = setTimeout(function () {
        sts.bar = null;
        busy.done = true;
        askCatalogue();
      }, rest);
      return;
    }
    sts.busy = null;
    if (raw.issue === 'NO_NETWORK') {
      sts.off = true;
    }
    showAlert(busy.what === 'buy' ? 'Achat impossible' : 'Désinstallation impossible',
      MI_ISSUES[raw.issue] || 'Ça n’a pas marché.', [{ label: 'OK', strong: true, run: null }]);
    if (raw.issue === 'PRICE_CHANGED' || raw.issue === 'UNKNOWN') {
      askCatalogue();
    }
    paintStore();
  }

  function storeStop() {
    miDone(sts, 'wait');
    clearTimeout(sts.bar);
    sts.bar = null;
    sts.busy = null;
  }

  miPages.store = {
    enter: function () {
      sts.error = '';
      $('mi-store').querySelector('.mi-body').scrollTop = 0;
      paintStore();
      askCatalogue();
    },
    leave: storeStop,
    forget: function () {
      storeStop();
      sts.apps = [];
      sts.loaded = false;
      sts.off = false;
      sts.error = '';
    },
    reach: function () {
      askCatalogue();
    },
    rects: function (add) {
      add('store-close');
      var clip = miClip('store');
      var buttons = $('store-list').querySelectorAll('[id^="store-"]');
      for (var i = 0; i < buttons.length; i++) {
        add(buttons[i].id, clip);
      }
    },
    tap: function (t) {
      if (t.closest('#store-close')) {
        closeMini();
        return;
      }
      var b = t.closest('[id^="store-get-"], [id^="store-open-"], [id^="store-del-"]');
      if (!b) {
        return;
      }
      var parts = b.id.split('-');
      if (parts[1] === 'get') {
        storeBuy(parts[2]);
      } else if (parts[1] === 'del') {
        storeRemove(parts[2]);
      } else if (miPages[MI_APPS[parts[2]]]) {
        closeMini();
        openMini(MI_APPS[parts[2]]);
      }
    },
    state: function (raw) {
      if (mi.open !== 'store') {
        return;
      }
      if (raw.kind === 'OUTCOME') {
        storeOutcome(raw);
        return;
      }
      miDone(sts, 'wait');
      sts.loaded = true;
      sts.off = raw.issue === 'NO_NETWORK';
      sts.error = raw.issue === 'OK' || sts.off ? '' : MI_ISSUES[raw.issue] || 'Ça n’a pas marché.';
      if (raw.issue === 'OK') {
        sts.apps = cleanCatalogue(raw.apps); // hors réseau, la dernière liste reste, grisée
      }
      if (sts.busy && sts.busy.done) {
        sts.busy = null;
      }
      paintStore();
    }
  };

  // --- Les notes ---

  // Elles vivent avec le téléphone, sans réseau. La page ne reçoit d'abord que des débuts de notes ; le texte entier
  // arrive à l'ouverture. Une note longue part en morceaux : un message de la page au jeu est borné.
  var NT_PART = 1800;
  var NT_ISSUES = {
    LIMIT: 'Trop de notes sur ce téléphone : supprimes-en une.',
    INVALID: 'Cette note ne peut pas être enregistrée.',
    NOT_FOUND: 'Cette note n’existe plus.',
    SERVER_FULL: 'Il n’y a plus de place pour de nouvelles notes.'
  };
  var nts = {
    list: [], // [{k, excerpt, length, at}], dans l'ordre du serveur
    loaded: false,
    error: '',
    view: 'list', // 'list' ou 'edit'
    k: 0, // la note ouverte (0 : une nouvelle)
    loading: false,
    original: '', // le texte tel qu'il est gardé
    sent: '', // le texte envoyé, en attente de réponse
    maxText: 2000,
    busy: '', // '', 'save' ou 'delete'
    kept: false, // le jeu garde un brouillon de cet écran
    wait: null,
    listWait: null
  };

  function noteIssue(issue) {
    return NT_ISSUES[issue] || MI_ISSUES[issue] || 'Ça n’a pas marché.';
  }

  /** Le texte sans caractères de commande (le saut de ligne reste, la tabulation devient une espace). */
  function cleanNoteText(raw) {
    var out = '';
    for (var i = 0; i < raw.length; i++) {
      var c = raw.charCodeAt(i);
      if (c === 9) {
        out += ' ';
      } else if (c === 10 || (c >= 32 && c !== 127)) {
        out += raw.charAt(i);
      }
    }
    return out;
  }

  function noteParts(words) {
    var parts = [];
    for (var i = 0; i < words.length; i += NT_PART) {
      parts.push(words.slice(i, i + NT_PART));
    }
    return parts;
  }

  function cleanNotes(list) {
    var out = [];
    list = Array.isArray(list) ? list : [];
    for (var i = 0; i < list.length && out.length < 1000; i++) {
      var n = list[i];
      if (n && finite(n.k) && n.k >= 1 && n.k === Math.floor(n.k)) {
        out.push({ k: n.k, excerpt: typeof n.excerpt === 'string' ? n.excerpt.slice(0, 80) : '',
          length: num(n.length, 0, 20000, 0), at: finite(n.at) ? Math.max(0, n.at) : 0 });
      }
    }
    return out;
  }

  function noteDirty() {
    return nts.view === 'edit' && !nts.loading && cleanNoteText($('nt-input').value) !== nts.original;
  }

  function paintNoteCount() {
    setText('nt-count', $('nt-input').value.length + ' / ' + nts.maxText);
  }

  /**
   * Le brouillon suit la frappe jusqu'au jeu, qui le garde quand le téléphone se range (la page, elle, est jetée) : en
   * morceaux comme un enregistrement, et abandonné dès qu'il n'y a plus rien à perdre.
   */
  function keepNoteDraft() {
    if (noteDirty()) {
      var parts = noteParts(cleanNoteText($('nt-input').value));
      if (!parts.length) {
        parts = [''];
      }
      nts.kept = true;
      for (var i = 0; i < parts.length; i++) {
        send({ a: 'noteDraft', note: nts.k, part: i, parts: parts.length, text: parts[i] });
      }
    } else if (nts.kept) {
      nts.kept = false;
      send({ a: 'noteDraftDrop' });
    }
  }

  function onNoteInput() {
    paintNoteCount();
    keepNoteDraft();
  }

  /** Le brouillon que le jeu rend à une page neuve : l'éditeur le reprendra à l'ouverture de Notes. */
  function takeNoteDraft(raw) {
    if (nts.view === 'edit' || !finite(raw.k) || raw.k < 0 || typeof raw.text !== 'string'
      || typeof raw.original !== 'string') {
      return;
    }
    resetEditor('edit');
    nts.k = Math.floor(raw.k);
    nts.original = raw.original;
    nts.kept = true;
    $('nt-input').maxLength = nts.maxText;
    $('nt-input').value = raw.text;
    paintNotes();
  }

  function paintNotes() {
    var edit = nts.view === 'edit';
    miClass('notes', 'edit', edit);
    miClass('notes', 'new', edit && nts.k === 0);
    miClass('notes', 'wait', edit ? nts.loading : !nts.loaded && !nts.error);
    miClass('notes', 'busy', !!nts.busy);
    miClass('notes', 'empty', !edit && nts.loaded && !nts.error && nts.list.length === 0);
    setText('nt-title', !edit ? 'Notes' : nts.k === 0 ? 'Nouvelle note' : 'Note');
    setText('nt-error', edit ? '' : nts.error);
    $('nt-input').maxLength = nts.maxText;
    paintNoteCount();
    var box = $('nt-list');
    clearBox(box);
    nts.list.forEach(function (n) {
      var row = el('div', 'nt-row');
      row.id = 'nt-row-' + n.k;
      row.appendChild(el('div', 'nt-excerpt', n.excerpt || 'Sans titre'));
      row.appendChild(el('div', 'nt-meta', threadWhen(n.at) + ' · ' + n.length + (n.length > 1 ? ' caractères' : ' caractère')));
      box.appendChild(row);
    });
    scheduleLayout(150);
  }

  function askNotes() {
    send({ a: 'notesList' });
    miExpect(nts, 'listWait', function () {
      nts.error = MI_SILENT;
      paintNotes();
    });
  }

  function resetEditor(view) {
    miDone(nts, 'wait');
    $('nt-input').blur();
    $('nt-input').value = '';
    nts.view = view;
    nts.k = 0;
    nts.loading = false;
    nts.original = '';
    nts.sent = '';
    nts.busy = '';
  }

  function showNoteList() {
    resetEditor('list');
    keepNoteDraft(); // enregistrée, supprimée, abandonnée ou inchangée
    $('mi-notes').querySelector('.mi-body').scrollTop = 0;
    paintNotes();
    askNotes();
  }

  function newNote() {
    miDone(nts, 'listWait');
    resetEditor('edit');
    paintNotes();
    scheduleLayout(150);
  }

  function openNote(k) {
    miDone(nts, 'listWait');
    resetEditor('edit');
    nts.k = k;
    nts.loading = true;
    send({ a: 'noteOpen', note: k });
    miExpect(nts, 'wait', function () {
      toast(MI_SILENT);
      showNoteList();
    });
    paintNotes();
  }

  function saveNote() {
    if (nts.busy || nts.loading) {
      return;
    }
    var words = cleanNoteText($('nt-input').value);
    if (!words.trim()) {
      toast('Écris quelque chose.');
      return;
    }
    if (nts.k && words === nts.original) {
      showNoteList(); // rien n'a changé
      return;
    }
    nts.busy = 'save';
    nts.sent = words;
    var parts = noteParts(words);
    for (var i = 0; i < parts.length; i++) {
      send({ a: 'noteSave', note: nts.k, part: i, parts: parts.length, text: parts[i] });
    }
    miExpect(nts, 'wait', function () {
      nts.busy = '';
      toast(MI_SILENT);
      paintNotes();
    });
    paintNotes();
  }

  function leaveEditor() {
    if (nts.busy) {
      return;
    }
    if (!noteDirty()) {
      showNoteList();
      return;
    }
    showAlert('Abandonner ?', 'Les changements ne seront pas enregistrés.', [
      { label: 'Continuer', run: null },
      { label: 'Abandonner', danger: true, run: function () {
        if (mi.open === 'notes') {
          showNoteList();
        }
      } }
    ]);
  }

  function deleteNote() {
    if (nts.busy || nts.loading || !nts.k) {
      return;
    }
    var k = nts.k;
    showAlert('Supprimer la note ?', 'Elle sera effacée de ce téléphone.', [
      { label: 'Annuler', run: null },
      { label: 'Supprimer', danger: true, run: function () {
        if (mi.open !== 'notes' || nts.k !== k || nts.busy) {
          return;
        }
        nts.busy = 'delete';
        send({ a: 'noteDelete', note: k });
        miExpect(nts, 'wait', function () {
          nts.busy = '';
          toast(MI_SILENT);
          paintNotes();
        });
        paintNotes();
      } }
    ]);
  }

  function noteOutcome(raw) {
    var action = raw.action === 'NOTES_SAVE' ? 'save' : 'delete';
    if (nts.busy !== action) {
      return;
    }
    miDone(nts, 'wait');
    nts.busy = '';
    if (raw.issue === 'OK') {
      toast(action === 'save' ? 'Note enregistrée' : 'Note supprimée');
      showNoteList();
      return;
    }
    showAlert(action === 'save' ? 'Note non enregistrée' : 'Suppression impossible', noteIssue(raw.issue),
      [{ label: 'OK', strong: true, run: null }]);
    paintNotes();
  }

  miPages.notes = {
    enter: function () {
      nts.error = '';
      if (nts.view === 'edit') {
        paintNotes(); // un brouillon laissé par la barre d'accueil
        return;
      }
      $('mi-notes').querySelector('.mi-body').scrollTop = 0;
      paintNotes();
      askNotes();
    },
    leave: function () {
      miDone(nts, 'wait');
      miDone(nts, 'listWait');
      nts.busy = '';
      if (nts.view === 'edit' && !noteDirty()) {
        resetEditor('list');
      }
    },
    forget: function () {
      miDone(nts, 'listWait');
      resetEditor('list');
      nts.kept = false; // le jeu garde le sien : il le rendra s'il est de ce téléphone
      nts.list = [];
      nts.loaded = false;
      nts.error = '';
    },
    reach: function () {}, // sans réseau
    rects: function (add) {
      if (nts.view === 'edit') {
        add('nt-back');
        add('nt-save');
        add('nt-input');
        add('nt-delete');
        return;
      }
      add('nt-close');
      add('nt-add');
      var clip = miClip('notes');
      var rows = $('nt-list').children;
      for (var i = 0; i < rows.length; i++) {
        add(rows[i].id, clip);
      }
    },
    tap: function (t) {
      if (t.closest('#nt-close')) {
        closeMini();
      } else if (t.closest('#nt-add')) {
        newNote();
      } else if (t.closest('#nt-back')) {
        leaveEditor();
      } else if (t.closest('#nt-save')) {
        saveNote();
      } else if (t.closest('#nt-delete')) {
        deleteNote();
      } else {
        var row = t.closest('.nt-row');
        if (row) {
          openNote(Number(row.id.slice(7)));
        }
      }
    },
    /** Entrée passe à la ligne : en jeu, la touche arrive à la page par le jeu, qui ne l'écrit pas. */
    key: function (e) {
      var input = $('nt-input');
      if (nts.view !== 'edit' || phoneEl.classList.contains('alert-open') || call.shown
        || document.activeElement !== input || !(e.key === 'Enter' || (e.keyCode || e.which) === 13)) {
        return false;
      }
      e.preventDefault();
      if (input.value.length < input.maxLength) {
        input.setRangeText('\n', input.selectionStart, input.selectionEnd, 'end');
        onNoteInput();
      }
      return true;
    },
    state: function (raw) {
      if (raw.kind === 'NOTE_DRAFT') {
        if (finite(raw.maxText) && raw.maxText >= 1) {
          nts.maxText = Math.min(20000, Math.floor(raw.maxText));
        }
        takeNoteDraft(raw);
        return;
      }
      if (mi.open !== 'notes') {
        return;
      }
      if (raw.kind === 'OUTCOME') {
        noteOutcome(raw);
        return;
      }
      if (finite(raw.maxText) && raw.maxText >= 1) {
        nts.maxText = Math.min(20000, Math.floor(raw.maxText));
      }
      if (raw.kind === 'NOTE') {
        if (nts.view !== 'edit' || !nts.loading || raw.k !== nts.k) {
          return;
        }
        miDone(nts, 'wait');
        nts.loading = false;
        if (raw.issue !== 'OK') {
          showAlert('Notes', noteIssue(raw.issue), [{ label: 'OK', strong: true, run: null }]);
          showNoteList();
          return;
        }
        nts.original = typeof raw.text === 'string' ? raw.text.slice(0, 20000) : '';
        $('nt-input').value = nts.original;
        paintNotes();
        return;
      }
      miDone(nts, 'listWait');
      nts.loaded = true;
      nts.error = raw.issue === 'OK' ? '' : noteIssue(raw.issue);
      nts.list = raw.issue === 'OK' ? cleanNotes(raw.notes) : [];
      paintNotes();
    }
  };

  // --- Les annonces ---

  // Les petites annonces de l'île, tous téléphones. Une annonce est désignée par son numéro k de cet écran ; d'un auteur
  // la page ne sait que le nom. Le prix est un texte libre, facultatif. « Contacter » demande au serveur le numéro joint
  // et ouvre le fil de Messages.
  var AD_PAGE = 20; // une page du serveur : pleine, il y en a peut-être d'autres
  var AD_MAX = 500;
  var AD_TITLE_MAX = 40;
  var AD_TEXT_MAX = 280;
  var AD_PRICE_MAX = 24;
  var AD_ISSUES = {
    INVALID: 'Il faut un titre ; le texte et le prix sont facultatifs.',
    NOT_FOUND: 'Cette annonce n’existe plus.',
    NO_NUMBER: 'Cette annonce n’a pas de numéro.',
    TOO_FAST: 'Trop d’annonces à la suite : attends un peu.',
    SERVER_FULL: 'Le tableau des annonces est plein.'
  };
  var ads = {
    mine: false,
    list: [], // [{k, author, title, text, price, hasNumber, at, mine}], la plus récente d'abord
    loaded: false,
    off: false,
    error: '',
    more: false,
    perPlayer: 3,
    keepDays: 7,
    view: 'list', // 'list' ou 'form'
    withNumber: false,
    busy: null, // {what: 'post'|'delete'|'contact', k}
    wait: null,
    listWait: null
  };

  function adIssue(issue) {
    if (issue === 'LIMIT') {
      return 'Tu as déjà ' + ads.perPlayer + ' annonces en cours : retires-en une.';
    }
    return AD_ISSUES[issue] || MI_ISSUES[issue] || 'Ça n’a pas marché.';
  }

  function cleanAds(list) {
    var out = [];
    list = Array.isArray(list) ? list : [];
    for (var i = 0; i < list.length && out.length < AD_PAGE; i++) {
      var a = list[i];
      if (a && finite(a.k) && a.k >= 1 && a.k === Math.floor(a.k)) {
        out.push({ k: a.k, author: text(a.author, 32), title: text(a.title, AD_TITLE_MAX), text: text(a.text, AD_TEXT_MAX),
          price: text(a.price, AD_PRICE_MAX), hasNumber: a.hasNumber === true, at: finite(a.at) ? Math.max(0, a.at) : 0,
          mine: a.mine === true });
      }
    }
    return out;
  }

  function adCard(a) {
    var card = el('div', 'ad-card');
    card.appendChild(el('div', 'ad-name', a.title));
    if (a.price) {
      card.appendChild(el('div', 'ad-cost', a.price));
    }
    if (a.text) {
      card.appendChild(el('div', 'ad-body', a.text));
    }
    var foot = el('div', 'ad-foot');
    foot.appendChild(el('span', 'ad-who', (a.mine ? 'Toi' : a.author) + ' · ' + threadWhen(a.at)));
    if (a.mine) {
      var del = el('span', 'ad-act ad-remove', 'Retirer');
      del.id = 'ad-del-' + a.k;
      foot.appendChild(del);
    } else if (a.hasNumber) {
      var contact = el('span', 'ad-act', 'Contacter');
      contact.id = 'ad-contact-' + a.k;
      foot.appendChild(contact);
    }
    card.appendChild(foot);
    return card;
  }

  function paintAds() {
    var form = ads.view === 'form';
    miClass('ads', 'form', form);
    miClass('ads', 'wait', !form && !ads.loaded && !ads.error);
    miClass('ads', 'off', ads.off);
    miClass('ads', 'busy', !!ads.busy);
    miClass('ads', 'more', !form && ads.more && !ads.off);
    miClass('ads', 'empty', !form && ads.loaded && !ads.off && !ads.error && ads.list.length === 0);
    miClass('ads', 'mine', ads.mine);
    setText('mi-ads-title', form ? 'Nouvelle annonce' : 'Annonces');
    setText('ad-error', form ? '' : ads.error);
    setText('ad-note', 'Une annonce reste ' + ads.keepDays + ' jours ; ' + ads.perPlayer + ' en cours au plus par personne.');
    $('ad-number').classList.toggle('on', ads.withNumber);
    var box = $('ad-list');
    clearBox(box);
    ads.list.forEach(function (a) { box.appendChild(adCard(a)); });
    scheduleLayout(150);
  }

  function askAds(before) {
    send({ a: 'adsList', mine: ads.mine, before: before });
    miExpect(ads, 'listWait', function () {
      ads.error = MI_SILENT;
      paintAds();
    });
  }

  function adTab(mine) {
    if (ads.mine !== mine) {
      ads.mine = mine;
      ads.list = [];
      ads.loaded = false;
      ads.more = false;
    }
    ads.error = '';
    $('mi-ads').querySelector('.mi-body').scrollTop = 0;
    paintAds();
    askAds(0);
  }

  function adFields() {
    return { title: cleanNoteText($('ad-title').value).trim(), price: cleanNoteText($('ad-price').value).trim(),
      text: cleanNoteText($('ad-text').value).trim() };
  }

  function clearAdForm() {
    ['ad-title', 'ad-price', 'ad-text'].forEach(function (id) {
      $(id).blur();
      $(id).value = '';
    });
    ads.withNumber = false;
    ads.view = 'list';
  }

  function newAd() {
    miDone(ads, 'listWait');
    ads.view = 'form';
    ads.error = '';
    $('mi-ads').querySelector('.mi-body').scrollTop = 0;
    paintAds();
  }

  function closeAdForm() {
    clearAdForm();
    paintAds();
    askAds(0);
  }

  function cancelAd() {
    if (ads.busy) {
      return;
    }
    var f = adFields();
    if (!f.title && !f.price && !f.text) {
      closeAdForm();
      return;
    }
    showAlert('Abandonner ?', 'L’annonce ne sera pas publiée.', [
      { label: 'Continuer', run: null },
      { label: 'Abandonner', danger: true, run: function () {
        if (mi.open === 'ads') {
          closeAdForm();
        }
      } }
    ]);
  }

  /** Un geste qui attend sa réponse : un seul à la fois ; le silence du serveur finit par se dire. */
  function adSend(busy, message) {
    ads.busy = busy;
    send(message);
    miExpect(ads, 'wait', function () {
      ads.busy = null;
      toast(MI_SILENT);
      paintAds();
    });
    paintAds();
  }

  function postAd() {
    if (ads.busy) {
      return;
    }
    var f = adFields();
    if (!f.title) {
      toast('Écris un titre.');
      return;
    }
    adSend({ what: 'post', k: 0 }, { a: 'adsPost', title: f.title, text: f.text, price: f.price, number: ads.withNumber });
  }

  function removeAd(k) {
    if (ads.busy) {
      return;
    }
    showAlert('Retirer l’annonce ?', 'Elle ne sera plus visible.', [
      { label: 'Annuler', run: null },
      { label: 'Retirer', danger: true, run: function () {
        if (mi.open === 'ads' && !ads.busy) {
          adSend({ what: 'delete', k: k }, { a: 'adsDelete', ad: k });
        }
      } }
    ]);
  }

  function contactAd(k) {
    if (!ads.busy) {
      adSend({ what: 'contact', k: k }, { a: 'adsContact', ad: k });
    }
  }

  function adFailed(title, issue) {
    if (issue === 'NO_NETWORK') {
      ads.off = true;
    }
    showAlert(title, adIssue(issue), [{ label: 'OK', strong: true, run: null }]);
    if (issue === 'NOT_FOUND' && ads.view === 'list') {
      askAds(0);
    }
    paintAds();
  }

  function adOutcome(raw) {
    var what = raw.action === 'ADS_POST' ? 'post' : 'delete';
    if (!ads.busy || ads.busy.what !== what) {
      return;
    }
    miDone(ads, 'wait');
    ads.busy = null;
    if (raw.issue !== 'OK') {
      adFailed(what === 'post' ? 'Annonce non publiée' : 'Retrait impossible', raw.issue);
      return;
    }
    toast(what === 'post' ? 'Annonce publiée' : 'Annonce retirée');
    if (what === 'post') {
      closeAdForm();
    } else {
      paintAds();
      askAds(0);
    }
  }

  function adContact(raw) {
    if (!ads.busy || ads.busy.what !== 'contact' || ads.busy.k !== raw.ad) {
      return;
    }
    miDone(ads, 'wait');
    ads.busy = null;
    var number = typeof raw.number === 'string' ? raw.number : '';
    if (raw.issue !== 'OK' || !NUMBER_RE.test(number)) {
      adFailed('Contact impossible', raw.issue === 'OK' ? 'NO_NUMBER' : raw.issue);
      return;
    }
    closeMini();
    openMsg();
    openThread(number, '');
  }

  miPages.ads = {
    enter: function () {
      ads.error = '';
      ads.off = false;
      if (ads.view === 'form') {
        paintAds(); // une annonce laissée en cours par la barre d'accueil
        return;
      }
      $('mi-ads').querySelector('.mi-body').scrollTop = 0;
      paintAds();
      askAds(0);
    },
    leave: function () {
      miDone(ads, 'wait');
      miDone(ads, 'listWait');
      ads.busy = null;
    },
    forget: function () {
      this.leave();
      clearAdForm();
      ads.mine = false;
      ads.list = [];
      ads.loaded = false;
      ads.more = false;
      ads.off = false;
      ads.error = '';
    },
    reach: function () {
      if (ads.view === 'list') {
        ads.off = false;
        askAds(0);
      }
    },
    rects: function (add) {
      var clip = miClip('ads');
      if (ads.view === 'form') {
        ['ad-cancel', 'ad-post'].forEach(function (id) { add(id); });
        ['ad-title', 'ad-price', 'ad-text', 'ad-number'].forEach(function (id) { add(id, clip); });
        return;
      }
      ['ad-close', 'ad-add'].forEach(function (id) { add(id); });
      ['ad-tab-all', 'ad-tab-mine'].forEach(function (id) { add(id, clip); });
      var zones = $('ad-list').querySelectorAll('[id^="ad-contact-"], [id^="ad-del-"]');
      for (var i = 0; i < zones.length; i++) {
        add(zones[i].id, clip);
      }
      add('ad-more', clip);
    },
    tap: function (t) {
      if (t.closest('#ad-close')) {
        closeMini();
      } else if (t.closest('#ad-add')) {
        newAd();
      } else if (t.closest('#ad-cancel')) {
        cancelAd();
      } else if (t.closest('#ad-post')) {
        postAd();
      } else if (t.closest('#ad-number')) {
        ads.withNumber = !ads.withNumber;
        $('ad-number').classList.toggle('on', ads.withNumber);
      } else if (t.closest('#ad-tab-all')) {
        adTab(false);
      } else if (t.closest('#ad-tab-mine')) {
        adTab(true);
      } else if (t.closest('#ad-more')) {
        if (ads.more && ads.list.length) {
          askAds(ads.list[ads.list.length - 1].k);
        }
      } else {
        var b = t.closest('.ad-act');
        if (b) {
          var parts = b.id.split('-');
          if (parts[1] === 'del') {
            removeAd(Number(parts[2]));
          } else {
            contactAd(Number(parts[2]));
          }
        }
      }
    },
    /** Entrée dans le texte passe à la ligne : en jeu, la touche arrive à la page par le jeu, qui ne l'écrit pas. */
    key: function (e) {
      var input = $('ad-text');
      if (ads.view !== 'form' || phoneEl.classList.contains('alert-open') || call.shown
        || document.activeElement !== input || !(e.key === 'Enter' || (e.keyCode || e.which) === 13)) {
        return false;
      }
      e.preventDefault();
      if (input.value.length < input.maxLength) {
        input.setRangeText('\n', input.selectionStart, input.selectionEnd, 'end');
      }
      return true;
    },
    state: function (raw) {
      if (mi.open !== 'ads') {
        return;
      }
      if (raw.kind === 'OUTCOME') {
        adOutcome(raw);
        return;
      }
      if (raw.kind === 'CONTACT') {
        adContact(raw);
        return;
      }
      if (raw.mine !== ads.mine) {
        return; // la réponse d'un onglet quitté
      }
      miDone(ads, 'listWait');
      if (finite(raw.perPlayer) && raw.perPlayer >= 0) {
        ads.perPlayer = Math.floor(raw.perPlayer);
      }
      if (finite(raw.keepDays) && raw.keepDays >= 1) {
        ads.keepDays = Math.floor(raw.keepDays);
      }
      ads.loaded = true;
      ads.off = raw.issue === 'NO_NETWORK';
      ads.error = raw.issue === 'OK' || ads.off ? '' : adIssue(raw.issue);
      if (raw.issue === 'OK') {
        var page = cleanAds(raw.ads);
        var last = ads.list.length ? ads.list[ads.list.length - 1].k : 0;
        if (!raw.before) {
          ads.list = page;
        } else if (raw.before === last) {
          ads.list = ads.list.concat(page).slice(0, AD_MAX);
        } else {
          return;
        }
        ads.more = page.length >= AD_PAGE && ads.list.length < AD_MAX;
      }
      paintAds();
    }
  };

  // --- La carte ---

  // Les antennes que ce téléphone a déjà captées, dans la dimension du joueur, avec leur portée ; le nord (vers les Z
  // décroissants) en haut. Le serveur ne dit leur état qu'avec du réseau ; la page ne devine rien.
  var MP_STATES = { UP: 'En service', DOWN: 'Hors service', UNKNOWN: 'État inconnu' };
  var MP_SHOWN = 256;
  var MP_SIDES = ['au nord', 'au nord-est', 'à l’est', 'au sud-est', 'au sud', 'au sud-ouest', 'à l’ouest', 'au nord-ouest'];
  var mps = {
    data: null, // la dernière carte reçue
    error: '',
    wait: null
  };

  function cleanMap(raw) {
    var map = { network: raw.network === true, range: num(raw.range, 0, 100000, 0), x: num(raw.x, -3e7, 3e7, 0),
      z: num(raw.z, -3e7, 3e7, 0), total: num(raw.total, 0, 100000, 0), elsewhere: num(raw.elsewhere, 0, 100000, 0),
      antennas: [] };
    var list = Array.isArray(raw.antennas) ? raw.antennas : [];
    for (var i = 0; i < list.length && map.antennas.length < MP_SHOWN; i++) {
      var a = list[i];
      if (a && finite(a.x) && finite(a.z)) {
        map.antennas.push({ operator: text(a.operator, 32), x: num(a.x, -3e7, 3e7, 0), z: num(a.z, -3e7, 3e7, 0),
          state: Object.prototype.hasOwnProperty.call(MP_STATES, a.state) ? a.state : 'UNKNOWN' });
      }
    }
    return map;
  }

  /** Où est ce point, vu du joueur : « 120 blocs au nord-est », ou « ici ». */
  function mapWhere(map, a) {
    var dx = a.x - map.x;
    var dz = a.z - map.z;
    var far = Math.round(Math.sqrt(dx * dx + dz * dz));
    if (far < 1) {
      return 'ici';
    }
    var side = (Math.round(Math.atan2(dx, -dz) / (Math.PI / 4)) + 8) % 8;
    return far + (far > 1 ? ' blocs ' : ' bloc ') + MP_SIDES[side];
  }

  /** Le carré qui tient le joueur, les antennes et leur portée : son coin nord-ouest et son côté, en blocs. */
  function mapSquare(map) {
    var minX = map.x;
    var maxX = map.x;
    var minZ = map.z;
    var maxZ = map.z;
    map.antennas.forEach(function (a) {
      minX = Math.min(minX, a.x - map.range);
      maxX = Math.max(maxX, a.x + map.range);
      minZ = Math.min(minZ, a.z - map.range);
      maxZ = Math.max(maxZ, a.z + map.range);
    });
    var side = Math.max(100, maxX - minX, maxZ - minZ) * 1.08;
    return { x: (minX + maxX - side) / 2, z: (minZ + maxZ - side) / 2, side: side };
  }

  function mapMark(plot, square, cls, x, z, across) {
    var mark = el('i', cls);
    mark.style.left = (100 * (x - square.x) / square.side) + '%';
    mark.style.top = (100 * (z - square.z) / square.side) + '%';
    if (across) {
      mark.style.width = mark.style.height = (100 * across / square.side) + '%';
    }
    plot.appendChild(mark);
  }

  function paintMap() {
    var map = mps.data;
    miClass('map', 'wait', !map && !mps.error);
    miClass('map', 'off', !!map && !map.network);
    miClass('map', 'drawn', !!map);
    miClass('map', 'empty', !!map && map.antennas.length === 0);
    setText('mp-error', mps.error);
    var plot = $('mp-marks');
    var legend = $('mp-legend');
    clearBox(plot);
    clearBox(legend);
    setText('mp-span', '');
    setText('mp-others', '');
    if (!map) {
      scheduleLayout(150);
      return;
    }
    var square = mapSquare(map);
    map.antennas.forEach(function (a) { mapMark(plot, square, 'mp-reach mp-' + a.state, a.x, a.z, 2 * map.range); });
    map.antennas.forEach(function (a) { mapMark(plot, square, 'mp-mast mp-' + a.state, a.x, a.z, 0); });
    mapMark(plot, square, 'mp-me', map.x, map.z, 0);
    setText('mp-span', 'Côté du carré : ' + Math.round(square.side) + ' blocs');
    map.antennas.forEach(function (a) {
      var row = el('div', 'mp-row');
      row.appendChild(el('i', 'mp-key mp-' + a.state));
      var words = el('div', 'mp-words');
      words.appendChild(el('div', 'mp-operator', a.operator || 'Antenne'));
      words.appendChild(el('div', 'mp-where', MP_STATES[a.state] + ' · ' + mapWhere(map, a)));
      row.appendChild(words);
      legend.appendChild(row);
    });
    var others = [];
    if (map.total > map.antennas.length) {
      others.push('Les ' + map.antennas.length + ' plus proches sont montrées.');
    }
    if (map.elsewhere > 0) {
      others.push(map.elsewhere + (map.elsewhere > 1 ? ' antennes captées' : ' antenne captée') + ' dans une autre dimension.');
    }
    setText('mp-others', others.join(' '));
    scheduleLayout(150);
  }

  function askMap() {
    send({ a: 'mapView' });
    miExpect(mps, 'wait', function () {
      mps.error = MI_SILENT;
      paintMap();
    });
  }

  miPages.map = {
    enter: function () {
      mps.error = '';
      mps.data = null; // la position et les états ont pu changer : on ne montre pas une carte d'avant
      $('mi-map').querySelector('.mi-body').scrollTop = 0;
      paintMap();
      askMap();
    },
    leave: function () {
      miDone(mps, 'wait');
    },
    forget: function () {
      miDone(mps, 'wait');
      mps.data = null;
      mps.error = '';
    },
    reach: function () {
      askMap();
    },
    rects: function (add) {
      add('mp-close');
      add('mp-refresh');
      add('mp-plot', miClip('map'));
    },
    tap: function (t) {
      if (t.closest('#mp-close')) {
        closeMini();
      } else if (t.closest('#mp-refresh')) {
        mps.error = '';
        paintMap();
        askMap();
      }
    },
    state: function (raw) {
      if (mi.open !== 'map') {
        return;
      }
      miDone(mps, 'wait');
      if (raw.issue === 'OK') {
        mps.data = cleanMap(raw);
        mps.error = '';
      } else {
        mps.data = null;
        mps.error = MI_ISSUES[raw.issue] || 'Ça n’a pas marché.';
      }
      paintMap();
    }
  };

  // ------------------------------------------------------------------------------------------- Application Ombre (T5, tâche 11)

  // Voir l'en-tête du fichier pour le contrat. Le serveur fait foi : la page ne juge ni un pseudo, ni un nom de canal,
  // ni un message, ni le réseau ; elle montre ce qu'on lui répond. Elle ne sait d'un auteur que son pseudo.
  var OM_PAGE = 100; // une page du serveur : pleine, il y en a peut-être d'autres
  var OM_MAX_LINES = 500; // messages gardés à l'écran
  var OM_CHANNELS = 500;
  var OM_PSEUDO_MAX = 16;
  var OM_CHANNEL_MAX = 32;
  var OM_TEXT_MAX = 1000;
  var OM_WAIT_MS = 4000; // sans réponse (geste trop rapproché ignoré par le serveur), la page le dit
  var OM_VIEWS = ['wait', 'first', 'home', 'channel'];
  var OM_ISSUES = {
    UNAVAILABLE: 'Ce pseudo n’est pas disponible.',
    INVALID: 'Ce n’est pas permis.',
    ALREADY_SET: 'Ce téléphone a déjà un pseudo.',
    SERVER_FULL: 'Ombre est plein.',
    TOO_FAST: 'Trop de gestes à la suite : attends un peu.',
    TOO_MANY: 'Tu as trop de canaux : quittes-en un.',
    EMPTY: 'Écris quelque chose.',
    TOO_LONG: 'Le message est trop long.',
    NOT_MEMBER: 'Tu n’es plus dans ce canal.',
    NO_NETWORK: 'Pas de réseau.',
    NO_PSEUDO: 'Choisis d’abord un pseudo.',
    NO_SESSION: 'Le téléphone n’est plus ouvert.',
    LOCKED: 'Le téléphone est verrouillé.',
    NO_BATTERY: 'La batterie est vide.',
    BANNED: 'Ce téléphone est banni d’Ombre.'
  };
  var OM_BAD_PSEUDO = 'Pseudo non permis : 3 à 16 caractères, sans accent ni espace.';
  var OM_BAD_CHANNEL = 'Un nom de canal fait 4 à 32 caractères.';
  var oms = {
    open: false,
    view: 'wait', // 'wait', 'first', 'home' ou 'channel'
    pseudo: '',
    channels: [], // [{name, key, fresh}], tels que le serveur les a donnés
    channel: null, // {name, key} du canal ouvert
    lines: [], // [{m, pseudo, text, at, mine}], du plus ancien au plus récent
    loaded: false, // le fil du canal ouvert a reçu une réponse
    more: false,
    off: false, // le serveur a dit « pas de réseau »
    maxText: 280,
    keepHours: 24,
    dot: false, // la pastille de l'icône
    pending: null, // le minuteur d'un geste qui écrit, en route
    reach: null // le dernier état du réseau vu dans la vue
  };

  /** Une nouvelle session : tout d'Ombre est oublié, saisies comprises. */
  function forgetShadow() {
    oms.view = 'wait';
    oms.pseudo = '';
    oms.channels = [];
    oms.channel = null;
    oms.lines = [];
    oms.loaded = false;
    oms.more = false;
    oms.off = false;
    oms.dot = false;
    oms.reach = null;
    shadowAnswered();
    $('om-pseudo').value = '';
    $('om-channel').value = '';
    $('om-input').value = '';
    setText('om-pseudo-error', '');
    setText('om-join-error', '');
  }

  /** La vue du jeu : la pastille de l'icône ; le réseau qui revient ou s'en va fait redemander ce qui est ouvert. */
  function shadowView(v) {
    oms.dot = v.shadowNew;
    paintShadowDot();
    var reach = v.lock !== 'UNLOCKED' ? null : v.airplane ? 'plane' : v.net && v.net.bars > 0 ? 'on' : 'none';
    var changed = oms.reach !== null && reach !== null && reach !== oms.reach;
    oms.reach = reach;
    if (oms.open && changed) {
      if (oms.view === 'channel') {
        askChannel(0);
      } else {
        askShadowHome();
      }
    }
  }

  function paintShadowDot() {
    $('shadow-badge').classList.toggle('gone', !oms.dot);
  }

  function dotFromChannels() {
    oms.dot = oms.channels.some(function (c) { return c.fresh; });
    paintShadowDot();
  }

  function askShadowHome() {
    send({ a: 'shadowHome' });
  }

  function askChannel(before) {
    if (oms.channel) {
      send({ a: 'shadowOpen', channel: oms.channel.name, before: before });
    }
  }

  function openShadow() {
    if (state.screen !== 'home' || oms.open || ecs.open || phs.open || msgs.open || tel.open || ant.open || !state.view
      || state.view.lock !== 'UNLOCKED') {
      return;
    }
    var icon = $('app-shadow').querySelector('.app-icon').getBoundingClientRect();
    var box = phoneEl.getBoundingClientRect();
    $('shadow').style.transformOrigin =
      Math.round(icon.left - box.left + icon.width / 2) + 'px ' + Math.round(icon.top - box.top + icon.height / 2) + 'px';
    oms.open = true;
    oms.view = 'wait';
    oms.channel = null;
    oms.off = false;
    paintShadow();
    phoneEl.classList.add('om-open');
    paintChrome();
    askShadowHome();
    scheduleLayout();
  }

  function closeShadow() {
    if (!oms.open) {
      return;
    }
    blurShadow();
    shadowAnswered();
    oms.open = false;
    oms.channel = null;
    oms.lines = [];
    phoneEl.classList.remove('om-open');
    paintChrome();
    scheduleLayout();
  }

  function showShadowHome() {
    blurShadow();
    oms.channel = null;
    oms.lines = [];
    oms.off = false;
    oms.view = oms.pseudo ? 'home' : 'first';
    $('om-home').scrollTop = 0;
    paintShadow();
    scheduleLayout(150);
  }

  function openChannel(name, key) {
    blurShadow();
    oms.channel = { name: name, key: key };
    oms.lines = [];
    oms.loaded = false;
    oms.more = false;
    oms.off = false;
    oms.view = 'channel';
    $('om-input').value = '';
    paintShadow();
    askChannel(0);
    scheduleLayout(150);
  }

  function cleanChannels(list) {
    var out = [];
    list = Array.isArray(list) ? list : [];
    for (var i = 0; i < list.length && out.length < OM_CHANNELS; i++) {
      var c = list[i];
      if (c && typeof c.name === 'string' && c.name && typeof c.key === 'string' && c.key) {
        out.push({ name: c.name.slice(0, 64), key: c.key.slice(0, 128), fresh: c.fresh === true });
      }
    }
    return out;
  }

  function cleanShadowLines(list) {
    var out = [];
    list = Array.isArray(list) ? list : [];
    for (var i = 0; i < list.length && out.length < OM_PAGE; i++) {
      var l = list[i];
      if (l && finite(l.m) && l.m >= 1 && l.m === Math.floor(l.m)) {
        out.push({
          m: l.m,
          pseudo: typeof l.pseudo === 'string' ? l.pseudo.slice(0, 32) : '',
          text: typeof l.text === 'string' ? l.text.slice(0, OM_TEXT_MAX) : '',
          at: finite(l.at) ? Math.max(0, l.at) : 0,
          mine: l.mine === true
        });
      }
    }
    return out;
  }

  function channelAt(key) {
    for (var i = 0; i < oms.channels.length; i++) {
      if (oms.channels[i].key === key) {
        return i;
      }
    }
    return -1;
  }

  function shadowSettings(raw) {
    if (finite(raw.maxText) && raw.maxText >= 1) {
      oms.maxText = Math.min(OM_TEXT_MAX, Math.floor(raw.maxText));
    }
    if (finite(raw.keepHours) && raw.keepHours >= 1) {
      oms.keepHours = Math.floor(raw.keepHours);
    }
  }

  /** Java appelle window.phone.shadow(objet) : voir l'en-tête du fichier. */
  function onShadow(raw) {
    if (!raw || typeof raw !== 'object') {
      return;
    }
    var key = typeof raw.key === 'string' ? raw.key : '';
    if (raw.kind === 'HOME') {
      shadowHome(raw);
    } else if (raw.kind === 'CHANNEL') {
      shadowChannel(raw);
    } else if (raw.kind === 'OUTCOME') {
      shadowOutcome(raw, key);
    } else if (raw.kind === 'NEW') {
      shadowNews(key);
    } else if (raw.kind === 'REMOVED') {
      if (oms.channel && oms.channel.key === key) {
        oms.lines = oms.lines.filter(function (l) { return l.m !== raw.m; });
        paintShadow();
      }
    } else if (raw.kind === 'CLOSED') {
      var i = channelAt(key);
      if (i >= 0) {
        oms.channels.splice(i, 1);
      }
      dotFromChannels();
      if (oms.open && oms.channel && oms.channel.key === key) {
        toast('L’équipe a fermé ce canal.');
        showShadowHome();
      } else {
        paintShadow();
      }
    }
    scheduleLayout(150);
  }

  function shadowHome(raw) {
    shadowSettings(raw);
    var issue = typeof raw.issue === 'string' ? raw.issue : '';
    if (issue !== 'OK') {
      if (issue === 'NO_NETWORK') {
        oms.off = true;
      } else if (OM_ISSUES[issue]) {
        toast(OM_ISSUES[issue]);
      }
      paintShadow();
      return;
    }
    oms.pseudo = typeof raw.pseudo === 'string' ? raw.pseudo.slice(0, OM_PSEUDO_MAX) : '';
    oms.channels = cleanChannels(raw.channels);
    dotFromChannels();
    if (oms.view !== 'channel') {
      oms.off = false;
      oms.view = oms.pseudo ? 'home' : 'first';
    }
    paintShadow();
  }

  function shadowChannel(raw) {
    shadowSettings(raw);
    if (!oms.open || oms.view !== 'channel') {
      return; // la réponse d'un canal quitté
    }
    var issue = typeof raw.issue === 'string' ? raw.issue : '';
    if (issue !== 'OK') {
      oms.loaded = true;
      if (issue === 'NO_NETWORK') {
        oms.off = true; // les derniers messages reçus restent, grisés
      } else {
        toast(OM_ISSUES[issue] || OM_ISSUES.INVALID);
        if (issue === 'NOT_MEMBER') {
          showShadowHome();
          askShadowHome();
          return;
        }
      }
      paintShadow();
      return;
    }
    if (raw.key !== oms.channel.key) {
      return;
    }
    if (typeof raw.name === 'string' && raw.name) {
      oms.channel.name = raw.name.slice(0, 64);
    }
    var list = cleanShadowLines(raw.messages);
    var older = finite(raw.before) && raw.before > 0;
    var box = $('om-channel-view');
    var atBottom = !oms.loaded || box.scrollHeight - box.scrollTop - box.clientHeight < 40;
    var height = box.scrollHeight;
    if (older) {
      var seen = {};
      oms.lines.forEach(function (l) { seen[l.m] = true; });
      oms.lines = list.filter(function (l) { return !seen[l.m]; }).concat(oms.lines);
      oms.more = list.length >= OM_PAGE && oms.lines.length < OM_MAX_LINES;
    } else {
      oms.lines = list;
      oms.more = list.length >= OM_PAGE;
    }
    oms.loaded = true;
    oms.off = false;
    var i = channelAt(oms.channel.key);
    if (i >= 0) {
      oms.channels[i].fresh = false;
    }
    dotFromChannels();
    paintShadow();
    if (older) {
      box.scrollTop = box.scrollTop + (box.scrollHeight - height); // ce qu'on lisait ne bouge pas
    } else if (atBottom) {
      box.scrollTop = box.scrollHeight;
    }
  }

  function shadowNews(key) {
    if (oms.open && oms.channel && oms.channel.key === key) {
      askChannel(0); // le message arrive sous les yeux : montré, donc lu
      return;
    }
    var i = channelAt(key);
    if (i >= 0) {
      oms.channels[i].fresh = true;
    }
    oms.dot = true;
    paintShadowDot();
    paintShadow();
  }

  function shadowOutcome(raw, key) {
    var action = typeof raw.action === 'string' ? raw.action : '';
    var issue = typeof raw.issue === 'string' ? raw.issue : '';
    var phrase = OM_ISSUES[issue] || OM_ISSUES.INVALID;
    shadowAnswered();
    if (action === 'PSEUDO') {
      if (issue === 'OK') {
        $('om-pseudo').value = '';
        setText('om-pseudo-error', '');
        blurShadow();
      } else {
        setText('om-pseudo-error', issue === 'INVALID' ? OM_BAD_PSEUDO : phrase);
      }
    } else if (action === 'JOIN') {
      if (issue === 'OK') {
        $('om-channel').value = '';
        setText('om-join-error', '');
        if (oms.open) {
          openChannel(typeof raw.name === 'string' ? raw.name.slice(0, 64) : '', key);
        }
      } else {
        setText('om-join-error', issue === 'INVALID' ? OM_BAD_CHANNEL : phrase);
      }
    } else if (action === 'SEND') {
      if (issue === 'OK') {
        $('om-input').value = '';
        askChannel(0);
      } else {
        // Le message reste dans le champ : rien n'est perdu.
        if (issue === 'NO_NETWORK') {
          oms.off = true;
        }
        toast(phrase);
      }
    } else if (action === 'LEAVE') {
      if (issue === 'OK') {
        var i = channelAt(key);
        if (i >= 0) {
          oms.channels.splice(i, 1);
        }
        dotFromChannels();
        toast('Canal quitté');
        showShadowHome();
      } else {
        toast(phrase);
      }
    }
    paintShadow();
  }

  // --- Gestes qui écrivent -----------------------------------------------------------------------------------------

  /** Un geste est en route : un seul à la fois, et le silence du serveur se dit. */
  function shadowAwait() {
    shadowAnswered();
    oms.pending = setTimeout(function () {
      oms.pending = null;
      paintShadow();
      toast('Pas de réponse : réessaie.');
    }, OM_WAIT_MS);
    paintShadow();
  }

  function shadowAnswered() {
    if (oms.pending !== null) {
      clearTimeout(oms.pending);
      oms.pending = null;
    }
  }

  function choosePseudo() {
    var pseudo = $('om-pseudo').value.trim();
    if (oms.pending !== null || !pseudo) {
      return;
    }
    setText('om-pseudo-error', '');
    send({ a: 'shadowPseudo', pseudo: pseudo });
    shadowAwait();
  }

  function joinChannel() {
    var name = $('om-channel').value.trim();
    if (oms.pending !== null || !name) {
      return;
    }
    setText('om-join-error', '');
    send({ a: 'shadowJoin', channel: name });
    shadowAwait();
  }

  function sendShadow() {
    var words = $('om-input').value;
    if (oms.pending !== null || !oms.channel || oms.off || !words.trim()) {
      return;
    }
    send({ a: 'shadowSend', channel: oms.channel.name, text: words });
    shadowAwait();
  }

  function askLeave() {
    if (!oms.channel) {
      return;
    }
    var name = oms.channel.name;
    blurShadow();
    showAlert('Quitter ce canal ?', 'Pour y revenir, il faudra réécrire son nom.', [
      { label: 'Annuler', strong: true, run: null },
      {
        label: 'Quitter',
        danger: true,
        run: function () {
          send({ a: 'shadowLeave', channel: name });
          shadowAwait();
        }
      }
    ]);
  }

  // --- Dessin ------------------------------------------------------------------------------------------------------

  function paintShadow() {
    var inChannel = oms.view === 'channel';
    for (var v = 0; v < OM_VIEWS.length; v++) {
      phoneEl.classList.toggle('om-is-' + OM_VIEWS[v], oms.view === OM_VIEWS[v]);
    }
    phoneEl.classList.toggle('om-is-off', oms.off);
    phoneEl.classList.toggle('om-is-none', oms.channels.length === 0);
    phoneEl.classList.toggle('om-is-quiet', inChannel && oms.loaded && !oms.off && oms.lines.length === 0);
    phoneEl.classList.toggle('om-is-loading', inChannel && !oms.loaded);
    phoneEl.classList.toggle('om-is-more', inChannel && oms.more);
    var hours = oms.keepHours === 1 ? '1 heure' : oms.keepHours + ' heures';
    setText('om-title', inChannel && oms.channel ? oms.channel.name : 'Ombre');
    setText('om-me', oms.view === 'home' || inChannel ? 'Tu es ' + oms.pseudo : '');
    setText('om-hint', 'Qui connaît le nom d’un canal peut le rejoindre. Les messages s’effacent au bout de ' + hours + '.');
    setText('om-silence', 'Aucun message depuis ' + hours);
    $('om-input').maxLength = oms.maxText;
    var busy = oms.pending !== null;
    $('om-pseudo-ok').classList.toggle('off', busy || !$('om-pseudo').value.trim());
    $('om-join').classList.toggle('off', busy || !$('om-channel').value.trim());
    $('om-send').classList.toggle('off', busy || oms.off || !$('om-input').value.trim());
    paintChannels();
    paintLines();
  }

  function paintChannels() {
    var box = $('om-list');
    clearBox(box);
    for (var i = 0; i < oms.channels.length; i++) {
      var c = oms.channels[i];
      var row = el('div', 'om-row' + (c.fresh ? ' fresh' : ''));
      row.id = 'om-row-' + i;
      row.setAttribute('data-i', String(i));
      row.appendChild(el('span', 'om-row-name', c.name));
      if (c.fresh) {
        row.appendChild(el('span', 'om-row-new'));
      }
      box.appendChild(row);
    }
  }

  function paintLines() {
    var box = $('om-lines');
    var view = $('om-channel-view');
    var kept = view.scrollTop;
    clearBox(box);
    for (var i = 0; i < oms.lines.length; i++) {
      var l = oms.lines[i];
      var line = el('div', 'om-msg' + (l.mine ? ' mine' : ''));
      var head = el('div', 'om-msg-head');
      head.appendChild(el('span', 'om-who', l.pseudo));
      head.appendChild(el('span', 'om-time', threadWhen(l.at)));
      line.appendChild(head);
      line.appendChild(el('div', 'om-text', l.text));
      box.appendChild(line);
    }
    view.scrollTop = kept;
  }

  function onShadowInput(e) {
    if (e.target.id === 'om-pseudo') {
      setText('om-pseudo-error', '');
    } else if (e.target.id === 'om-channel') {
      setText('om-join-error', '');
    }
    paintShadow();
    scheduleLayout(150);
  }

  // --- Gestes, touches, mise en page -------------------------------------------------------------------------------

  function blurShadow() {
    var a = document.activeElement;
    if (a && $('shadow').contains(a)) {
      a.blur();
    }
  }

  function shadowTap(t) {
    if (t.closest('#home-bar') || t.closest('#om-close')) {
      closeShadow();
      return;
    }
    if (t.closest('input')) {
      return;
    }
    if (t.closest('#om-pseudo-ok')) {
      choosePseudo();
    } else if (t.closest('#om-join')) {
      joinChannel();
    } else if (t.closest('#om-send')) {
      sendShadow();
    } else if (t.closest('#om-back')) {
      showShadowHome();
      askShadowHome();
    } else if (t.closest('#om-leave')) {
      askLeave();
    } else if (t.closest('#om-more')) {
      if (oms.lines.length > 0) {
        askChannel(oms.lines[0].m);
      }
    } else if (t.closest('.om-row')) {
      var c = oms.channels[Number(t.closest('.om-row').getAttribute('data-i'))];
      if (c) {
        openChannel(c.name, c.key);
      }
    } else {
      blurShadow();
    }
  }

  /** Entrée dans un champ vaut son bouton. */
  function shadowKey(e) {
    var c = e.keyCode || e.which || 0;
    if (!oms.open || call.shown || phoneEl.classList.contains('alert-open') || !(e.key === 'Enter' || c === 13)) {
      return false;
    }
    var id = document.activeElement ? document.activeElement.id : '';
    var run = id === 'om-pseudo' ? choosePseudo : id === 'om-channel' ? joinChannel : id === 'om-input' ? sendShadow : null;
    if (!run) {
      return false;
    }
    e.preventDefault();
    if (!e.repeat) {
      run();
    }
    return true;
  }

  function shadowRects(add) {
    if (oms.view === 'channel') {
      add('om-back');
      add('om-leave');
      add('om-input');
      add('om-send');
      var cv = $('om-channel-view').getBoundingClientRect();
      add('om-more', { left: cv.left, top: cv.top, right: cv.right, bottom: cv.bottom });
    } else {
      add('om-close');
      if (oms.view === 'first') {
        add('om-pseudo');
        add('om-pseudo-ok');
      } else if (oms.view === 'home') {
        var sc = $('om-home').getBoundingClientRect();
        var clip = { left: sc.left, top: sc.top, right: sc.right, bottom: sc.bottom };
        add('om-channel', clip);
        add('om-join', clip);
        var rows = $('om-list').children;
        for (var i = 0; i < rows.length; i++) {
          add(rows[i].id, clip);
        }
      }
    }
    add('home-bar');
  }

  // ------------------------------------------------------------------------------------------- Application Messages (T3, tâche 10)

  // Java appelle window.phone.messages(objet) à chaque état de la messagerie : la liste des conversations (LIST), le fil
  // ouvert (THREAD), l'issue d'un envoi (OUTCOME) et « X écrit… » (TYPING), écran ouvert ou non (la liste y arrive aussi
  // à la livraison d'un message). La page n'a aucune règle : elle montre ce qu'elle reçoit et envoie des gestes que Java
  // relit puis que le serveur rejoue. Seules bornes écrites ici : les limites du serveur (280 caractères), pour ne pas
  // proposer ce qu'il refuserait. Tout texte vient de textContent ; aucun message ni numéro n'est écrit dans un journal.
  var MSG_MAX = 280; // MessageRules.MAX_TEXT
  var MSG_CHATS = 50; // MessageRules.MAX_CONVERSATIONS
  var MSG_LINES = 200; // MessageRules.MAX_MESSAGES
  var NUMBER_RE = /^(555[0-9]{4}|06[0-9]{8})$/; // un numéro : « 555 » et quatre chiffres, ou ancienne carte « 06 » (SimNumbers.parse)
  var UUID_RE_ANY = /^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$/;
  var MSG_OUTCOMES = ['DELIVERED', 'UNDELIVERED', 'BAD_NUMBER', 'SELF', 'EMPTY', 'TOO_FAST', 'FULL', 'NO_PHOTO', 'BAD_VOICE'];
  var MSG_TYPING_SHOW_MS = 3500; // « écrit… » reste ce temps après le dernier signal (le serveur en relaie un toutes les 2 s)
  var MSG_TYPING_SEND_MS = 2000;
  var MSG_SEND_GAP_MS = 400; // deux envois plus proches ne partent pas (touche maintenue, double toucher)
  var MSG_GAP_LABEL_MS = 3600000; // une heure d'écart : une étiquette de temps dans le fil
  var MSG_TEXTS = { BAD_NUMBER: 'Numéro invalide', EMPTY: 'Message vide', NO_PHOTO: 'Photo introuvable' };

  var msgs = {
    open: false,
    loaded: false, // une liste est arrivée
    chats: [],
    unread: {}, // numéro -> non lus de la dernière liste
    thread: null, // { number, name, lines, loaded } : le fil ouvert
    newOpen: false, // la feuille « Nouveau message »
    requested: false, // la liste a été demandée à cette session déverrouillée
    typingUntil: 0,
    typingSent: 0,
    sentAt: 0,
    share: '', // l'id d'une photo à envoyer : la prochaine conversation ouverte la reçoit (lot T4, tâche 7)
    gesture: '' // 'send' | 'resend' | 'photo' : le dernier geste d'envoi (seul un envoi de texte vide le champ)
  };

  function cleanChats(list) {
    var out = [];
    list = Array.isArray(list) ? list : [];
    for (var i = 0; i < list.length && out.length < MSG_CHATS; i++) {
      var c = list[i];
      if (c && typeof c === 'object' && typeof c.number === 'string' && NUMBER_RE.test(c.number)) {
        out.push({
          number: c.number,
          name: text(c.name, MAX_TEXT),
          preview: text(c.preview, 80),
          at: finite(c.at) ? Math.max(0, c.at) : 0,
          out: c.out === true,
          undelivered: c.undelivered === true,
          unread: num(c.unread, 0, MSG_LINES, 0),
          photo: c.photo === true,
          extra: c.extra === 'LOCATION' || c.extra === 'VOICE' || c.extra === 'CONTACT' ? c.extra : ''
        });
      }
    }
    return out;
  }

  function cleanLines(list) {
    var out = [];
    list = Array.isArray(list) ? list : [];
    for (var i = Math.max(0, list.length - MSG_LINES); i < list.length; i++) {
      var l = list[i];
      if (l && typeof l === 'object' && typeof l.id === 'string' && UUID_RE_ANY.test(l.id) && typeof l.text === 'string') {
        out.push({
          id: l.id,
          out: l.out === true,
          text: text(l.text, MSG_MAX),
          at: finite(l.at) ? Math.max(0, l.at) : 0,
          undelivered: l.undelivered === true,
          photo: typeof l.photo === 'string' && UUID_RE_ANY.test(l.photo) ? l.photo.toLowerCase() : '',
          photoGone: l.photoGone === true,
          extra: cleanExtra(l.extra)
        });
      }
    }
    return out;
  }

  /** Une position, un vocal ou un contact d'une bulle (bouton « + ») ; nul si ce n'est pas l'un des trois, bien formé. */
  function cleanExtra(x) {
    if (!x || typeof x !== 'object') {
      return null;
    }
    if (x.kind === 'LOCATION' && finite(x.x) && finite(x.z) && typeof x.dim === 'string') {
      return { kind: 'LOCATION', x: Math.round(x.x), z: Math.round(x.z), dim: text(x.dim, 64) };
    }
    if (x.kind === 'VOICE' && typeof x.id === 'string' && UUID_RE_ANY.test(x.id) && finite(x.ms)) {
      return { kind: 'VOICE', id: x.id.toLowerCase(), ms: Math.max(0, Math.round(x.ms)), gone: x.gone === true };
    }
    if (x.kind === 'CONTACT' && typeof x.number === 'string' && NUMBER_RE.test(x.number)) {
      return { kind: 'CONTACT', name: text(x.name, 32), number: x.number };
    }
    return null;
  }

  /** Le nom d'un numéro : le carnet reçu, puis celui d'une conversation (le serveur le met à jour avec la liste). */
  function msgNameOf(number) {
    var n = nameOf(number);
    if (n) {
      return n;
    }
    for (var i = 0; i < msgs.chats.length; i++) {
      if (msgs.chats[i].number === number) {
        return msgs.chats[i].name;
      }
    }
    return '';
  }

  function chatOf(number) {
    for (var i = 0; i < msgs.chats.length; i++) {
      if (msgs.chats[i].number === number) {
        return msgs.chats[i];
      }
    }
    return null;
  }

  function paintBadge(total) {
    var b = $('msg-badge');
    b.textContent = total > 99 ? '99+' : String(total);
    b.classList.toggle('gone', total <= 0);
  }

  /** Java appelle window.phone.messages(objet) : voir l'en-tête de cette section. */
  function onMessages(raw) {
    if (!raw || typeof raw !== 'object') {
      return;
    }
    var i;
    if (raw.kind === 'LIST') {
      var chats = cleanChats(raw.chats);
      var before = msgs.unread;
      var known = msgs.loaded;
      var next = {};
      var total = 0;
      var fresh = null;
      for (i = 0; i < chats.length; i++) {
        var c = chats[i];
        next[c.number] = c.unread;
        total += c.unread;
        var viewing = msgs.thread !== null && msgs.thread.number === c.number;
        if (fresh === null && c.unread > (before[c.number] || 0) && !viewing) {
          fresh = c;
        }
      }
      msgs.chats = chats;
      msgs.unread = next;
      msgs.loaded = true;
      paintBadge(total);
      if (msgs.open && !msgs.thread) {
        paintMsgList();
      }
      if (msgs.thread) {
        var open = chatOf(msgs.thread.number);
        if (open && open.unread > 0) {
          send({ a: 'msgOpen', number: msgs.thread.number }); // le fil est sous les yeux : il est lu
        }
      }
      if (fresh !== null && known && state.view && state.view.lock === 'UNLOCKED') {
        toast('Message de ' + (fresh.name || formatNumber(fresh.number)));
      }
      scheduleLayout(150);
    } else if (raw.kind === 'THREAD') {
      var number = typeof raw.number === 'string' ? raw.number : '';
      if (msgs.thread && msgs.thread.number === number) {
        var lines = cleanLines(raw.lines);
        var seen = msgs.thread.lines.length;
        if (lines.length > seen && !lines[lines.length - 1].out) {
          msgs.typingUntil = 0; // l'autre vient d'écrire : « écrit… » s'efface devant son message
        }
        msgs.thread.name = text(raw.name, MAX_TEXT);
        msgs.thread.lines = lines;
        msgs.thread.loaded = true;
        paintThread(false);
        scheduleLayout(150);
      }
    } else if (raw.kind === 'OUTCOME') {
      onOutcome(raw);
    } else if (raw.kind === 'TYPING') {
      if (msgs.thread && msgs.thread.number === raw.number) {
        msgs.typingUntil = performance.now() + MSG_TYPING_SHOW_MS;
        paintTyping();
      }
    }
  }

  /** L'issue d'un envoi : rangé (distribué ou non), le champ se vide ; refusé, le texte reste et le serveur dit pourquoi. */
  function onOutcome(raw) {
    var outcome = MSG_OUTCOMES.indexOf(raw.outcome) >= 0 ? raw.outcome : '';
    var message = text(raw.message, 200);
    var stored = outcome === 'DELIVERED' || outcome === 'UNDELIVERED';
    if (stored && msgs.gesture === 'send' && msgs.thread && msgs.thread.number === raw.number) {
      $('mt-input').value = '';
      paintCompose();
    }
    if (message) {
      toast(message);
    } else if (outcome && !stored) {
      toast(MSG_TEXTS[outcome] || 'Message non envoyé');
    }
  }

  /** L'heure d'un message, à l'heure locale du serveur : « 14:05 », ou « Hier 14:05 », « Lundi 14:05 », « 03/12 14:05 ». */
  function threadWhen(at) {
    if (!at || !state.view) {
      return '';
    }
    var d = new Date(at + state.view.zoneOffsetSeconds * 1000);
    var hm = two(d.getUTCHours()) + ':' + two(d.getUTCMinutes());
    var day = recentWhen(at);
    return day === hm ? hm : day + ' ' + hm;
  }

  function paintMsgList() {
    phoneEl.classList.toggle('msg-waiting', !msgs.loaded);
    var box = $('msg-list');
    clearBox(box);
    if (msgs.chats.length === 0) {
      box.appendChild(emptyRow('Aucune conversation'));
    }
    for (var i = 0; i < msgs.chats.length; i++) {
      var c = msgs.chats[i];
      var shownPreview = c.extra === 'LOCATION' ? 'Position' : c.extra === 'VOICE' ? 'Message vocal'
        : c.extra === 'CONTACT' ? 'Contact' : c.photo ? 'Photo' + (c.preview ? ' · ' + c.preview : '') : c.preview;
      var sub = (c.undelivered ? 'Non distribué · ' : c.out ? 'Vous : ' : '') + shownPreview.replace(/\s+/g, ' ');
      var row = telRow('msg-chat-' + i, c.name || formatNumber(c.number), sub);
      row.classList.add('msg-row');
      row.classList.toggle('unread', c.unread > 0);
      row.classList.toggle('bad', c.undelivered);
      row.insertBefore(el('span', 'msg-dot'), row.firstChild);
      row.appendChild(el('span', 'tel-when', recentWhen(c.at)));
      if (c.unread > 0) {
        row.appendChild(el('span', 'msg-count', c.unread > 99 ? '99+' : String(c.unread)));
      }
      row.setAttribute('data-open', c.number);
      box.appendChild(row);
    }
  }

  function paintThread(stick) {
    var t = msgs.thread;
    if (!t) {
      return;
    }
    var shownName = t.name || msgNameOf(t.number);
    $('mt-title').textContent = shownName ? shownName + ' · ' + formatNumber(t.number) : formatNumber(t.number);
    paintAvatar($('mt-avatar'), shownName);
    var sc = $('mt-scroll');
    var near = stick || sc.scrollHeight - sc.scrollTop - sc.clientHeight < 60;
    var box = $('mt-bubbles');
    clearBox(box);
    if (t.loaded && t.lines.length === 0) {
      box.appendChild(el('div', 'mt-empty', 'Aucun message'));
    }
    var last = 0;
    for (var i = 0; i < t.lines.length; i++) {
      var l = t.lines[i];
      if (i === 0 || l.at - last > MSG_GAP_LABEL_MS) {
        box.appendChild(el('div', 'mt-when', threadWhen(l.at)));
      }
      last = l.at;
      var hasPhoto = l.photo !== '';
      var b = el('div', 'bubble ' + (l.out ? 'out' : 'in') + (l.undelivered ? ' bad' : '') + (hasPhoto ? ' photo' : '')
        + (l.extra ? ' extra' : ''), hasPhoto || l.extra ? '' : l.text);
      b.id = 'bubble-' + i;
      if (l.extra) {
        fillExtra(b, l.extra, i);
      }
      if (hasPhoto) {
        var pic = el('div', 'mt-photo');
        pic.setAttribute('data-photo', l.photo);
        pic.setAttribute('data-gone', l.photoGone ? '1' : '0');
        var pimg = document.createElement('img');
        pimg.setAttribute('alt', '');
        pic.appendChild(pimg);
        pic.appendChild(el('span', 'mt-photo-note', ''));
        b.appendChild(pic);
        if (l.text) {
          b.appendChild(el('div', 'mt-caption', l.text));
        }
        fillThreadPhoto(pic);
      }
      box.appendChild(b);
      if (hasPhoto && !l.out && !l.photoGone && phs.removed[l.photo] !== true) {
        // Une photo reçue : « Enregistrer » la met dans la galerie de ce téléphone (sans nouveau fichier).
        var actions = el('div', 'mt-photo-actions');
        if (photoInGallery(l.photo)) {
          actions.appendChild(el('span', 'mt-saved', 'Enregistrée'));
        } else {
          var save = el('span', 'mt-save', 'Enregistrer');
          save.id = 'mt-save-' + i;
          save.setAttribute('data-save', l.photo);
          actions.appendChild(save);
        }
        box.appendChild(actions);
      }
      if (l.undelivered) {
        var u = el('div', 'mt-undelivered');
        u.appendChild(el('span', 'mt-undelivered-text', 'Non distribué'));
        var again = el('span', 'mt-resend', 'Renvoyer');
        again.id = 'mt-resend-' + i;
        again.setAttribute('data-resend', l.id);
        u.appendChild(again);
        box.appendChild(u);
      }
    }
    paintCompose();
    paintTyping();
    if (near) {
      sc.scrollTop = sc.scrollHeight;
    }
    paintVoices();
    wantThreadPhotos();
  }

  // Les photos d'un fil (lot T4, tâche 7) : les images viennent de la même voie que la galerie (phone.photos), celles qu'on
  // voit seulement ; la page n'en garde que PH_KEEP (la mémoire de Java les redonne).

  var thWantKey = '';

  function photoInGallery(id) {
    for (var i = 0; i < phs.photos.length; i++) {
      if (phs.photos[i].id === id) {
        return true;
      }
    }
    return false;
  }

  /** Montre l'image d'une bulle photo, ou ce qui en tient lieu (chargement, introuvable, retirée par l'équipe). */
  function fillThreadPhoto(pic) {
    var id = pic.getAttribute('data-photo');
    var img = pic.firstChild;
    var note = pic.lastChild;
    var gone = pic.getAttribute('data-gone') === '1' || phs.removed[id] === true;
    var src = gone ? '' : phs.images[id];
    if (src) {
      if (img.getAttribute('src') !== src) {
        img.setAttribute('src', src);
      }
      img.style.visibility = 'visible';
      note.textContent = '';
    } else {
      img.removeAttribute('src');
      img.style.visibility = 'hidden';
      note.textContent = gone ? 'Photo retirée' : phs.missing[id] ? 'Photo introuvable' : 'Chargement…';
    }
    pic.classList.toggle('mt-photo-off', !src);
  }

  /** Une image est arrivée (ou introuvable) : les bulles qui la montrent se remplissent, sans refaire le fil. */
  function refreshThreadPhotos() {
    if (!msgs.thread) {
      return;
    }
    var pics = $('mt-bubbles').querySelectorAll('.mt-photo');
    for (var i = 0; i < pics.length; i++) {
      fillThreadPhoto(pics[i]);
    }
  }

  /** Les images des bulles qu'on voit (24 au plus, les plus récentes d'abord) : seules celles-là sont demandées. */
  function wantThreadPhotos() {
    if (!msgs.thread) {
      thWantKey = '';
      return;
    }
    var sc = $('mt-scroll').getBoundingClientRect();
    var pics = $('mt-bubbles').querySelectorAll('.mt-photo');
    var ids = [];
    for (var i = pics.length - 1; i >= 0 && ids.length < PH_WANT; i--) {
      var r = pics[i].getBoundingClientRect();
      var id = pics[i].getAttribute('data-photo');
      if (r.bottom > sc.top - 120 && r.top < sc.bottom + 120 && pics[i].getAttribute('data-gone') !== '1'
        && !phs.images[id] && !phs.missing[id] && !phs.removed[id] && ids.indexOf(id) < 0) {
        ids.push(id);
      }
    }
    var key = ids.join(',');
    if (key !== thWantKey) {
      thWantKey = key;
      if (ids.length > 0) {
        send({ a: 'photoWant', ids: ids });
      }
    }
  }

  function savePhoto(id) {
    if (!UUID_RE_ANY.test(id)) {
      return;
    }
    phs.saving = performance.now();
    send({ a: 'photoSave', id: id });
  }

  /** « Partager » dans la visionneuse : l'appli Messages s'ouvre, la prochaine conversation choisie reçoit la photo. */
  function sharePhoto() {
    var id = phs.viewer;
    if (!id || phs.removed[id]) {
      return;
    }
    closePhotos();
    openMsg();
    if (msgs.open) {
      msgs.share = id;
      paintMsgShare();
    }
  }

  function paintMsgShare() {
    var on = msgs.share !== '';
    setText('msg-title', on ? 'Envoyer la photo à…' : 'Messages');
    setText('msg-close', on ? 'Annuler' : 'Accueil');
  }

  /** Le bouton d'envoi s'éteint quand il n'y a rien à envoyer. */
  function paintCompose() {
    $('mt-send').classList.toggle('off', $('mt-input').value.trim() === '');
  }

  function paintTyping() {
    var on = msgs.thread !== null && performance.now() < msgs.typingUntil;
    var sc = $('mt-scroll');
    var near = sc.scrollHeight - sc.scrollTop - sc.clientHeight < 60;
    $('mt-typing').classList.toggle('show', on);
    if (on && near) {
      sc.scrollTop = sc.scrollHeight;
    }
  }

  function tickMsg() {
    if (msgs.typingUntil && performance.now() >= msgs.typingUntil) {
      msgs.typingUntil = 0;
      paintTyping();
    }
  }

  function openMsg() {
    if (state.screen !== 'home' || msgs.open || tel.open || ant.open || !state.view || state.view.lock !== 'UNLOCKED') {
      return;
    }
    var icon = $('app-messages').querySelector('.app-icon').getBoundingClientRect();
    var box = phoneEl.getBoundingClientRect();
    $('msg').style.transformOrigin =
      Math.round(icon.left - box.left + icon.width / 2) + 'px ' + Math.round(icon.top - box.top + icon.height / 2) + 'px';
    msgs.open = true;
    $('msg-scroll').scrollTop = 0;
    paintMsgList();
    phoneEl.classList.add('msg-open');
    paintChrome();
    send({ a: 'msgList' });
    scheduleLayout();
  }

  function closeMsg() {
    if (!msgs.open) {
      return;
    }
    closeNForm();
    closeThread();
    msgs.share = '';
    paintMsgShare();
    msgs.open = false;
    phoneEl.classList.remove('msg-open');
    paintChrome();
    scheduleLayout();
  }

  function openThread(number, name) {
    if (!NUMBER_RE.test(number)) {
      return;
    }
    msgs.thread = { number: number, name: name || '', lines: [], loaded: false };
    msgs.typingUntil = 0;
    msgs.typingSent = 0;
    msgs.gesture = '';
    $('mt-input').value = '';
    $('mt-scroll').scrollTop = 0;
    paintThread(true);
    phoneEl.classList.add('msg-thread-open');
    send({ a: 'msgOpen', number: number });
    send({ a: 'photoList' }); // « Enregistrer » ou « Enregistrée » : la galerie à jour
    if (msgs.share !== '') {
      // Une photo à partager : elle part dans cette conversation, puis la conversation reprend sa vie normale.
      var shared = msgs.share;
      msgs.share = '';
      paintMsgShare();
      msgs.gesture = 'photo';
      send({ a: 'msgSendPhoto', number: number, id: shared });
    }
    scheduleLayout();
  }

  function closeThread() {
    if (!msgs.thread) {
      return;
    }
    mxReset();
    msgs.thread = null;
    thWantKey = '';
    msgs.typingUntil = 0;
    var focused = document.activeElement;
    if (focused && focused.blur) {
      focused.blur();
    }
    $('mt-input').value = '';
    phoneEl.classList.remove('msg-thread-open');
    paintMsgList();
    scheduleLayout();
  }

  /** « Envoyer » : le texte part tel quel (borné à 280 par le champ) ; le champ ne se vide qu'à l'issue du serveur. */
  function sendMsg() {
    var t = msgs.thread;
    if (!t) {
      return;
    }
    var value = $('mt-input').value;
    var now = performance.now();
    if (value.trim() === '' || value.length > MSG_MAX || now - msgs.sentAt < MSG_SEND_GAP_MS) {
      return;
    }
    msgs.sentAt = now;
    msgs.gesture = 'send';
    send({ a: 'msgSend', number: t.number, text: value });
  }

  function resendMsg(id) {
    var t = msgs.thread;
    if (!t || !UUID_RE_ANY.test(id)) {
      return;
    }
    msgs.gesture = 'resend';
    send({ a: 'msgResend', number: t.number, id: id });
  }

  /** Une saisie : le bouton se met à jour, et le serveur apprend (au plus toutes les 2 s) que l'on écrit. */
  function onMsgInput() {
    paintCompose();
    var t = msgs.thread;
    var now = performance.now();
    if (t && $('mt-input').value !== '' && (msgs.typingSent === 0 || now - msgs.typingSent >= MSG_TYPING_SEND_MS)) {
      msgs.typingSent = now;
      send({ a: 'msgTyping', number: t.number });
    }
  }

  function deleteThread() {
    var t = msgs.thread;
    if (!t) {
      return;
    }
    var shownName = t.name || msgNameOf(t.number) || formatNumber(t.number);
    showAlert('Supprimer la conversation ?', 'La conversation avec ' + shownName + ' sera effacée de cette carte SIM.',
      [{ label: 'Annuler', strong: false, run: null },
        { label: 'Supprimer', danger: true, run: function () {
          send({ a: 'msgDelete', number: t.number });
          closeThread();
        } }]);
  }

  // La feuille « Nouveau message » : un numéro, ou un contact du carnet.

  function openNForm() {
    if (!msgs.open || msgs.newOpen) {
      return;
    }
    msgs.newOpen = true;
    $('nform-number').value = '';
    $('nform-scroll').scrollTop = 0;
    paintNForm();
    phoneEl.classList.add('nform-open');
    send({ a: 'phoneApp' }); // le carnet (phone.directory) : les contacts à choisir
    scheduleLayout();
  }

  function closeNForm() {
    if (!msgs.newOpen) {
      return;
    }
    msgs.newOpen = false;
    var focused = document.activeElement;
    if (focused && focused.blur) {
      focused.blur();
    }
    phoneEl.classList.remove('nform-open');
    scheduleLayout();
  }

  function paintNForm() {
    var box = $('nform-contacts');
    clearBox(box);
    $('nform-head').classList.toggle('gone', tel.contacts.length === 0);
    for (var i = 0; i < tel.contacts.length; i++) {
      var c = tel.contacts[i];
      if (!NUMBER_RE.test(c.number)) {
        continue;
      }
      var row = telRow('nform-contact-' + i, c.name || formatNumber(c.number), formatNumber(c.number));
      row.setAttribute('data-new', c.number);
      box.appendChild(row);
    }
  }

  /** « Écrire » : le numéro saisi (sans espaces) ouvre son fil ; le serveur juge s'il part. */
  function writeToNumber() {
    var number = $('nform-number').value.replace(/\s+/g, '');
    if (!NUMBER_RE.test(number)) {
      toast(MSG_TEXTS.BAD_NUMBER);
      return;
    }
    closeNForm();
    openThread(number, msgNameOf(number));
  }

  function msgTap(t) {
    if (msgs.newOpen) {
      if (t.closest('#nform-cancel')) {
        closeNForm();
      } else if (t.closest('#nform-ok')) {
        writeToNumber();
      } else {
        var pick = t.closest('[data-new]');
        if (pick) {
          var n = pick.getAttribute('data-new');
          closeNForm();
          openThread(n, msgNameOf(n));
        } else if (!t.closest('input')) {
          var f = document.activeElement;
          if (f && f.tagName === 'INPUT' && f.blur) {
            f.blur();
          }
        }
      }
      return;
    }
    if (t.closest('#home-bar')) {
      closeMsg();
      return;
    }
    if (msgs.thread) {
      if (mxTap(t)) {
        return;
      }
      if (t.closest('#mt-back')) {
        closeThread();
      } else if (t.closest('#mt-delete')) {
        deleteThread();
      } else if (t.closest('#mt-send')) {
        sendMsg();
      } else {
        var again = t.closest('[data-resend]');
        var keep = t.closest('[data-save]');
        if (mxBubbleTap(t)) {
          return;
        }
        if (again) {
          resendMsg(again.getAttribute('data-resend'));
        } else if (keep) {
          savePhoto(keep.getAttribute('data-save'));
        } else if (!t.closest('input')) {
          var focused = document.activeElement;
          if (focused && focused.tagName === 'INPUT' && focused.blur) {
            focused.blur();
          }
        }
      }
      return;
    }
    if (t.closest('#msg-close')) {
      closeMsg();
    } else if (t.closest('#msg-add')) {
      openNForm();
    } else {
      var row = t.closest('[data-open]');
      if (row) {
        var number = row.getAttribute('data-open');
        openThread(number, msgNameOf(number));
      }
    }
  }

  /**
   * Les touches quand la messagerie a la main : Entrée envoie (depuis le champ du fil) ou ouvre le fil du numéro saisi
   * (depuis la feuille). Une touche maintenue (repeat) ne renvoie pas.
   */
  function msgKey(e) {
    if (!msgs.open || call.shown || phoneEl.classList.contains('alert-open')) {
      return false;
    }
    var c = e.keyCode || e.which || 0;
    var enter = e.key === 'Enter' || c === 13;
    if (!enter) {
      return false;
    }
    if (msgs.newOpen) {
      e.preventDefault();
      if (!e.repeat) {
        writeToNumber();
      }
      return true;
    }
    if (msgs.thread) {
      e.preventDefault();
      if (!e.repeat) {
        sendMsg();
      }
      return true;
    }
    return false;
  }

  function msgRects(add) {
    if (msgs.newOpen) {
      add('nform-cancel');
      add('nform-ok');
      add('nform-number');
      var ns = $('nform-scroll').getBoundingClientRect();
      var nclip = { left: ns.left, top: ns.top, right: ns.right, bottom: ns.bottom };
      var picks = $('nform-contacts').querySelectorAll('[id^="nform-contact-"]');
      for (var p = 0; p < picks.length; p++) {
        add(picks[p].id, nclip);
      }
      return;
    }
    if (msgs.thread) {
      if (mxRects(add)) {
        return;
      }
      add('mt-back');
      add('mt-delete');
      add('mt-plus');
      add('mt-input');
      add('mt-send');
      var ts = $('mt-scroll').getBoundingClientRect();
      var tclip = { left: ts.left, top: ts.top, right: ts.right, bottom: ts.bottom };
      var agains = $('mt-bubbles').querySelectorAll('[id^="mt-resend-"]');
      for (var a = 0; a < agains.length; a++) {
        add(agains[a].id, tclip);
      }
      var saves = $('mt-bubbles').querySelectorAll('[id^="mt-save-"]');
      for (var sv = 0; sv < saves.length; sv++) {
        add(saves[sv].id, tclip);
      }
      add('home-bar');
      wantThreadPhotos();
      return;
    }
    add('msg-close');
    add('msg-add');
    var sc = $('msg-scroll').getBoundingClientRect();
    var clip = { left: sc.left, top: sc.top, right: sc.right, bottom: sc.bottom };
    var rows = $('msg-list').querySelectorAll('[id^="msg-chat-"]');
    for (var i = 0; i < rows.length; i++) {
      add(rows[i].id, clip);
    }
    add('home-bar');
  }

  // ------------------------------------------------------------------------------------------- Messages : le bouton « + »

  // Le bouton « + » à gauche du champ : Photo (de la galerie du téléphone), Image de cet ordinateur (le jeu ouvre la boîte
  // de choix du système, réduit l'image et l'envoie comme une photo), Position, Vocal (le micro est lu par Java : la page
  // n'y a pas accès), Contact. Page -> Java : {"a":"msgSendLocation","number"} ; {"a":"msgSendContact","number","contact",
  // "name"} ; {"a":"voiceRec"} ; {"a":"voiceSend","number"} ; {"a":"voiceCancel"} ; {"a":"voicePlay","id"} ;
  // {"a":"voiceStopPlay"} ; {"a":"photoImport"} ; {"a":"msgOverlay","open":bool} (une couche est ouverte : Échap la ferme au
  // lieu de fermer l'écran). Java -> page : phone.voice({kind}) : REC {ms, level, full}, REC_ERROR {reason}, SENT, SHORT,
  // PLAY {id, ms, total}, ENDED {id}, READY {id}, MISSING {id}, PLAY_ERROR {id}, IMPORT {state, reason, id}. Le serveur
  // décide de tout (droit de voir, de l'envoyer, tailles) ; la page ne montre que ce qu'il répond. Boîtes de layout de plus :
  // mt-plus, mt-m-<photo|import|loc|voice|contact>, mt-pick-cancel, mt-pick-<n>, mt-cont-cancel, mt-cont-<n>, mt-rec-cancel,
  // mt-rec-send, mt-vclose, mt-play-<n>.
  var MX_IMPORT_REASONS = {
    CANCEL: '',
    NO_DIALOG: 'Choix de fichier indisponible',
    UNREADABLE: 'Image illisible',
    FILE_TOO_BIG: 'Fichier trop gros',
    TOO_BIG: 'Image trop lourde',
    PLAYER_FULL: 'Galerie pleine',
    TOO_BIG_BYTES: 'Image trop lourde'
  };
  var MX_DIMS = { overworld: 'Surface', the_nether: 'Nether', the_end: 'End' };

  var mx = {
    menu: false,
    picker: false,
    contacts: false,
    viewer: '', // l'image montrée en grand (data:) ; '' sans visionneuse
    viewerId: '',
    recording: false,
    recMs: 0,
    level: 0,
    playing: '', // l'identifiant du vocal qu'on entend
    playMs: 0,
    playTotal: 0,
    loading: '', // le vocal demandé au serveur
    missing: {},
    importNumber: '',
    importing: false,
    pickKey: '',
    overlay: false
  };

  function mxDimName(dim) {
    var key = dim.indexOf(':') >= 0 ? dim.slice(dim.indexOf(':') + 1) : dim;
    return MX_DIMS[key] || key.replace(/_/g, ' ');
  }

  function mxClock(ms) {
    var s = Math.floor(Math.max(0, ms) / 1000);
    return Math.floor(s / 60) + ':' + two(s % 60);
  }

  /** Le contenu d'une bulle position, vocal ou contact. */
  function fillExtra(b, x, i) {
    if (x.kind === 'LOCATION') {
      b.appendChild(el('div', 'mt-x-title', 'Position'));
      b.appendChild(el('div', 'mt-x-sub', 'X ' + x.x + ' · Z ' + x.z));
      b.appendChild(el('div', 'mt-x-sub', mxDimName(x.dim)));
    } else if (x.kind === 'VOICE') {
      var row = el('div', 'mt-voice');
      if (x.gone) {
        row.appendChild(el('span', 'mt-x-sub', 'Vocal introuvable'));
      } else {
        var play = el('span', 'mt-vplay');
        play.id = 'mt-play-' + i;
        play.setAttribute('data-play', x.id);
        play.setAttribute('data-ms', String(x.ms));
        play.appendChild(el('span', 'mt-vicon'));
        row.appendChild(play);
        var bar = el('span', 'mt-vbar');
        bar.appendChild(document.createElement('i'));
        row.appendChild(bar);
        row.appendChild(el('span', 'mt-vtime', mxClock(x.ms)));
      }
      b.appendChild(row);
    } else if (x.kind === 'CONTACT') {
      b.appendChild(el('div', 'mt-x-title', 'Contact'));
      b.appendChild(el('div', 'mt-x-sub', x.name || formatNumber(x.number)));
      b.appendChild(el('div', 'mt-x-sub', formatNumber(x.number)));
    }
  }

  /** Les boutons de lecture montrent où l'on en est (sans refaire le fil). */
  function paintVoices() {
    var plays = $('mt-bubbles').querySelectorAll('.mt-vplay');
    for (var i = 0; i < plays.length; i++) {
      var id = plays[i].getAttribute('data-play');
      var total = Number(plays[i].getAttribute('data-ms')) || 0;
      var on = mx.playing === id;
      plays[i].classList.toggle('on', on);
      plays[i].classList.toggle('wait', mx.loading === id);
      var row = plays[i].parentNode;
      var fill = row.querySelector('.mt-vbar i');
      var label = row.querySelector('.mt-vtime');
      var shownTotal = on && mx.playTotal > 0 ? mx.playTotal : total;
      fill.style.width = on && shownTotal > 0 ? Math.min(100, Math.round(100 * mx.playMs / shownTotal)) + '%' : '0%';
      label.textContent = on ? mxClock(mx.playMs) + ' / ' + mxClock(shownTotal) : mxClock(total);
    }
  }

  function mxOverlayOpen() {
    return mx.menu || mx.picker || mx.contacts || mx.viewer !== '' || mx.recording;
  }

  /** Java apprend si une couche est ouverte : Échap la ferme au lieu de fermer l'écran. */
  function mxPaint() {
    var open = mxOverlayOpen();
    phoneEl.classList.toggle('mt-menu-open', mx.menu);
    phoneEl.classList.toggle('mt-pick-open', mx.picker);
    phoneEl.classList.toggle('mt-cont-open', mx.contacts);
    phoneEl.classList.toggle('mt-view-open', mx.viewer !== '');
    phoneEl.classList.toggle('mt-recording', mx.recording);
    if (open !== mx.overlay) {
      mx.overlay = open;
      send({ a: 'msgOverlay', open: open });
    }
    scheduleLayout();
  }

  function mxReset() {
    if (mx.recording) {
      send({ a: 'voiceCancel' });
    }
    if (mx.playing || mx.loading) {
      send({ a: 'voiceStopPlay' });
    }
    mx.menu = false;
    mx.picker = false;
    mx.contacts = false;
    mx.viewer = '';
    mx.viewerId = '';
    mx.recording = false;
    mx.playing = '';
    mx.loading = '';
    mx.importing = false;
    mxPaint();
  }

  /** Échap : ferme la couche du dessus (visionneuse, feuille, menu, enregistrement), jamais la conversation. */
  function mxEscape() {
    if (!msgs.thread) {
      return;
    }
    if (mx.viewer) {
      mx.viewer = '';
      mx.viewerId = '';
    } else if (mx.recording) {
      mx.recording = false;
      send({ a: 'voiceCancel' });
    } else if (mx.picker) {
      mx.picker = false;
    } else if (mx.contacts) {
      mx.contacts = false;
    } else if (mx.menu) {
      mx.menu = false;
    }
    mxPaint();
  }

  function mxRects(add) {
    if (mx.viewer) {
      add('mt-vclose');
      return true;
    }
    if (mx.picker) {
      add('mt-pick-cancel');
      var cells = $('mt-pick-grid').children;
      var ps = $('mt-pick-scroll').getBoundingClientRect();
      var pclip = { left: ps.left, top: ps.top, right: ps.right, bottom: ps.bottom };
      for (var i = 0; i < cells.length; i++) {
        add(cells[i].id, pclip);
      }
      wantMxPicker();
      return true;
    }
    if (mx.contacts) {
      add('mt-cont-cancel');
      var rows = $('mt-cont-list').querySelectorAll('[id^="mt-cont-"]');
      var cs = $('mt-cont-scroll').getBoundingClientRect();
      var cclip = { left: cs.left, top: cs.top, right: cs.right, bottom: cs.bottom };
      for (var c = 0; c < rows.length; c++) {
        add(rows[c].id, cclip);
      }
      return true;
    }
    if (mx.recording) {
      add('mt-rec-cancel');
      add('mt-rec-send');
      return true;
    }
    if (mx.menu) {
      var items = ['photo', 'import', 'loc', 'voice', 'contact'];
      for (var m = 0; m < items.length; m++) {
        add('mt-m-' + items[m]);
      }
      add('mt-plus');
      return true;
    }
    return false;
  }

  /** Un toucher de la conversation quand une couche est ouverte ou sur le « + » ; vrai s'il est pris. */
  function mxTap(t) {
    var number = msgs.thread.number;
    if (mx.viewer) {
      mx.viewer = '';
      mx.viewerId = '';
      mxPaint();
      return true; // un clic n'importe où (le fond, l'image ou la croix) ferme la visionneuse
    }
    if (mx.recording) {
      if (t.closest('#mt-rec-cancel')) {
        mx.recording = false;
        send({ a: 'voiceCancel' });
        mxPaint();
      } else if (t.closest('#mt-rec-send')) {
        mx.recording = false;
        send({ a: 'voiceSend', number: number });
        mxPaint();
      }
      return true;
    }
    if (mx.picker) {
      if (t.closest('#mt-pick-cancel')) {
        mx.picker = false;
        mxPaint();
      } else {
        var cell = t.closest('.ph-cell');
        var id = cell ? cell.getAttribute('data-photo') : '';
        if (id && UUID_RE_ANY.test(id)) {
          mx.picker = false;
          msgs.gesture = 'photo';
          send({ a: 'msgSendPhoto', number: number, id: id });
          mxPaint();
        }
      }
      return true;
    }
    if (mx.contacts) {
      if (t.closest('#mt-cont-cancel')) {
        mx.contacts = false;
        mxPaint();
      } else {
        var row = t.closest('[data-cont]');
        if (row) {
          var cn = row.getAttribute('data-cont');
          var name = (row.getAttribute('data-name') || formatNumber(cn)).slice(0, 32).replace(/\s+/g, ' ').trim();
          mx.contacts = false;
          if (NUMBER_RE.test(cn) && name) {
            msgs.gesture = 'contact';
            send({ a: 'msgSendContact', number: number, contact: cn, name: name });
          }
          mxPaint();
        }
      }
      return true;
    }
    if (mx.menu) {
      var item = t.closest('[data-mx]');
      mx.menu = false;
      if (item) {
        mxChoose(item.getAttribute('data-mx'), number);
      }
      mxPaint();
      return true;
    }
    if (t.closest('#mt-plus')) {
      var f = document.activeElement;
      if (f && f.tagName === 'INPUT' && f.blur) {
        f.blur();
      }
      mx.menu = true;
      mxPaint();
      return true;
    }
    return false;
  }

  function mxChoose(kind, number) {
    if (kind === 'photo') {
      mx.picker = true;
      mx.pickKey = '';
      $('mt-pick-scroll').scrollTop = 0;
      paintMxPicker();
      send({ a: 'photoList' });
    } else if (kind === 'import') {
      if (!mx.importing) {
        mx.importNumber = number;
        send({ a: 'photoImport' });
      }
    } else if (kind === 'loc') {
      msgs.gesture = 'location';
      send({ a: 'msgSendLocation', number: number });
    } else if (kind === 'voice') {
      mx.recording = true;
      mx.recMs = 0;
      mx.level = 0;
      mxPaintRec();
      send({ a: 'voiceRec' });
    } else if (kind === 'contact') {
      mx.contacts = true;
      paintMxContacts();
      send({ a: 'phoneApp' }); // le carnet (phone.directory)
    }
  }

  function paintMxPicker() {
    phoneEl.classList.toggle('mt-pick-none', phs.loaded && phs.photos.length === 0);
    var box = $('mt-pick-grid');
    while (box.children.length > phs.photos.length) {
      box.removeChild(box.lastChild);
    }
    for (var i = 0; i < phs.photos.length; i++) {
      var cell = box.children[i];
      if (!cell) {
        cell = el('div', 'ph-cell');
        cell.id = 'mt-pick-' + i;
        cell.appendChild(document.createElement('img'));
        cell.firstChild.setAttribute('alt', '');
        box.appendChild(cell);
      }
      cell.setAttribute('data-photo', phs.photos[i].id);
      fillCell(cell, phs.photos[i]);
    }
  }

  function wantMxPicker() {
    var ids = [];
    var sc = $('mt-pick-scroll').getBoundingClientRect();
    var cells = $('mt-pick-grid').children;
    for (var i = 0; i < cells.length && ids.length < PH_WANT; i++) {
      var r = cells[i].getBoundingClientRect();
      var id = cells[i].getAttribute('data-photo');
      if (r.bottom > sc.top && r.top < sc.bottom && id && !phs.images[id] && !phs.missing[id] && !phs.removed[id]) {
        ids.push(id);
      }
    }
    var key = ids.join(',');
    if (key !== mx.pickKey) {
      mx.pickKey = key;
      if (ids.length > 0) {
        send({ a: 'photoWant', ids: ids });
      }
    }
  }

  /** Un état des photos est arrivé : la feuille « Photo » le suit. */
  function mxPhotos() {
    if (mx.picker) {
      paintMxPicker();
    }
  }

  function paintMxContacts() {
    var box = $('mt-cont-list');
    clearBox(box);
    var n = 0;
    for (var i = 0; i < tel.contacts.length; i++) {
      var c = tel.contacts[i];
      if (!NUMBER_RE.test(c.number)) {
        continue;
      }
      var row = telRow('mt-cont-' + i, c.name || formatNumber(c.number), formatNumber(c.number));
      row.setAttribute('data-cont', c.number);
      row.setAttribute('data-name', c.name || '');
      box.appendChild(row);
      n++;
    }
    $('mt-cont-empty').classList.toggle('gone', n > 0);
  }

  function mxPaintRec() {
    setText('mt-rec-time', mxClock(mx.recMs));
    $('mt-rec-level').style.width = Math.round(100 * Math.max(0.04, Math.min(1, mx.level))) + '%';
    mxPaint();
  }

  /** Ce que Java dit du micro, de la lecture et de l'import : voir l'en-tête de cette section. */
  function onVoice(raw) {
    if (!raw || typeof raw !== 'object') {
      return;
    }
    var id = typeof raw.id === 'string' && UUID_RE_ANY.test(raw.id) ? raw.id.toLowerCase() : '';
    switch (raw.kind) {
      case 'REC':
        if (mx.recording) {
          mx.recMs = finite(raw.ms) ? Math.max(0, raw.ms) : 0;
          mx.level = finite(raw.level) ? raw.level : 0;
          mxPaintRec();
          if (raw.full === true && msgs.thread) {
            mx.recording = false; // la durée maximale est atteinte : le vocal part tel quel
            send({ a: 'voiceSend', number: msgs.thread.number });
            mxPaint();
          }
        }
        break;
      case 'REC_ERROR':
        mx.recording = false;
        mxPaint();
        toast(raw.reason === 'NO_MIC' ? 'Micro indisponible' : 'Vocal non envoyé');
        break;
      case 'SHORT':
        toast('Vocal trop court');
        break;
      case 'PLAY':
        mx.loading = '';
        mx.playing = id;
        mx.playMs = finite(raw.ms) ? Math.max(0, raw.ms) : 0;
        mx.playTotal = finite(raw.total) ? Math.max(0, raw.total) : 0;
        paintVoices();
        break;
      case 'ENDED':
        if (mx.playing === id) {
          mx.playing = '';
          paintVoices();
        }
        break;
      case 'READY':
        break;
      case 'MISSING':
        mx.loading = '';
        mx.missing[id] = true;
        paintVoices();
        toast('Vocal introuvable');
        break;
      case 'PLAY_ERROR':
        mx.loading = '';
        paintVoices();
        toast('Lecture impossible');
        break;
      case 'IMPORT':
        onImport(raw);
        break;
      default:
        break;
    }
  }

  function onImport(raw) {
    if (raw.state === 'WAIT') {
      mx.importing = true;
    } else if (raw.state === 'SENDING') {
      mx.importing = true;
      toast('Envoi de l’image…');
    } else if (raw.state === 'DONE') {
      mx.importing = false;
      var id = typeof raw.id === 'string' && UUID_RE_ANY.test(raw.id) ? raw.id.toLowerCase() : '';
      if (id && msgs.thread && msgs.thread.number === mx.importNumber) {
        msgs.gesture = 'photo';
        send({ a: 'msgSendPhoto', number: mx.importNumber, id: id });
      }
    } else {
      mx.importing = false;
      var why = Object.prototype.hasOwnProperty.call(MX_IMPORT_REASONS, raw.reason) ? MX_IMPORT_REASONS[raw.reason]
        : 'Image non envoyée';
      if (why) {
        toast(why);
      }
    }
  }

  /** Un toucher sur une bulle : une image s'ouvre en grand, un vocal se lit ou s'arrête. Vrai s'il est pris. */
  function mxBubbleTap(t) {
    var pic = t.closest('.mt-photo');
    if (pic && pic.getAttribute('data-gone') !== '1') {
      var pid = pic.getAttribute('data-photo');
      var src = phs.images[pid];
      if (src && phs.removed[pid] !== true) {
        mx.viewer = src;
        mx.viewerId = pid;
        $('mt-vimg').setAttribute('src', src);
        mxPaint();
      }
      return true;
    }
    var play = t.closest('[data-play]');
    if (play) {
      var vid = play.getAttribute('data-play');
      if (mx.playing === vid || mx.loading === vid) {
        mx.playing = '';
        mx.loading = '';
        send({ a: 'voiceStopPlay' });
      } else if (UUID_RE_ANY.test(vid)) {
        mx.playing = '';
        mx.loading = vid;
        send({ a: 'voicePlay', id: vid });
      }
      paintVoices();
      return true;
    }
    return false;
  }

  // ------------------------------------------------------------------------------------------- Application Écho (T5, tâche 10)

  // Voir l'en-tête du fichier pour le contrat. Le serveur fait foi : la page ne compte pas elle-même les « j'aime », ne
  // décide ni du réseau, ni du droit de publier comme Mairie ; elle montre ce qu'on lui répond. Sans réseau, la dernière
  // page reçue reste à l'écran, grisée, sous « Pas de réseau ».
  var EC_FEEDS = ['ALL', 'MENTIONS', 'MINE'];
  var EC_PAGE = 20; // une page du serveur : pleine, il y en a peut-être d'autres
  var EC_THUMBS = 20;
  var EC_MAX_POSTS = 200; // publications gardées à l'écran
  var EC_KEEP = 40; // vignettes gardées dans la page
  var EC_TEXT_MAX = 1000;
  var EC_WAIT_MS = 4000; // sans réponse (geste trop rapproché ignoré par le serveur), la page le dit
  var EC_THUMB_TRIES = 3; // après une publication avec photo : redemandes du fil tant que la vignette n'est pas faite
  var EC_THUMB_WAIT_MS = 1500;
  var EC_EMPTY = {
    ALL: 'Aucune publication pour le moment',
    MENTIONS: 'Personne ne t’a encore mentionné',
    MINE: 'Tu n’as encore rien publié'
  };
  var EC_ISSUES = {
    EMPTY: 'Écris un texte ou ajoute une photo.',
    TOO_LONG: 'Le texte est trop long.',
    TOO_FAST: 'Trop de gestes à la suite : attends un peu.',
    SUSPENDED: 'Ton compte Écho est suspendu.',
    NO_NETWORK: 'Pas de réseau.',
    NOT_IN_GALLERY: 'Cette photo n’est plus dans la galerie.',
    NOT_OFFICIAL: 'Seuls la Mairie et l’équipe publient en son nom.',
    OFFICIAL_LIMIT: 'La Mairie a déjà publié tous ses messages du jour.',
    NO_SUCH_POST: 'Cette publication n’existe plus.',
    REFUSED: 'Geste refusé.',
    NO_SESSION: 'Le téléphone n’est plus ouvert.',
    LOCKED: 'Le téléphone est verrouillé.',
    NO_BATTERY: 'La batterie est vide.'
  };
  var ecs = {
    open: false,
    feed: 'ALL',
    posts: [], // les publications du fil montré
    loaded: false, // une réponse du serveur pour ce fil
    more: false,
    off: false, // le serveur a dit « pas de réseau »
    mayOfficial: false,
    maxText: 280,
    unread: 0,
    thumbs: {}, // k -> data:…
    thumbOrder: [],
    thumbGone: {},
    wantKey: '',
    compose: false,
    picker: false,
    photo: '', // la photo jointe (identifiant de la galerie)
    official: false,
    pickKey: '',
    sending: null, // le minuteur de la publication en route
    thumbTries: 0, // les redemandes qui restent pour la vignette de la publication qu'on vient de faire
    thumbTimer: null,
    asked: {}, // k -> l'instant d'un « j'aime » en route
    viewer: 0,
    full: '', // data:… de la photo en entier
    fullGone: '', // pourquoi elle ne se montre pas
    reach: null // le dernier état du réseau vu dans la vue (pour redemander quand il change)
  };

  /** Une nouvelle session : tout d'Écho est oublié, brouillon compris. */
  function forgetEcho() {
    ecs.feed = 'ALL';
    ecs.posts = [];
    ecs.loaded = false;
    ecs.more = false;
    ecs.off = false;
    ecs.mayOfficial = false;
    ecs.unread = 0;
    ecs.thumbs = {};
    ecs.thumbOrder = [];
    ecs.thumbGone = {};
    ecs.asked = {};
    ecs.reach = null;
    echoSent();
    stopThumbWait();
    clearDraft();
  }

  function clearDraft() {
    ecs.photo = '';
    ecs.official = false;
    $('ec-input').value = '';
  }

  function cleanPost(p) {
    if (!p || typeof p !== 'object' || !finite(p.k) || p.k < 1 || p.k !== Math.floor(p.k)) {
      return null;
    }
    return {
      k: p.k,
      name: typeof p.name === 'string' ? p.name.slice(0, 40) : '',
      verified: p.verified === true,
      text: typeof p.text === 'string' ? p.text.slice(0, EC_TEXT_MAX) : '',
      photo: p.photo === true,
      thumb: p.photo === true && p.thumb === true,
      at: finite(p.at) ? Math.max(0, p.at) : 0,
      likes: finite(p.likes) ? Math.max(0, Math.floor(p.likes)) : 0,
      liked: p.liked === true,
      mine: p.mine === true
    };
  }

  function cleanPosts(list) {
    var out = [];
    list = Array.isArray(list) ? list : [];
    for (var i = 0; i < list.length && out.length < EC_PAGE; i++) {
      var p = cleanPost(list[i]);
      if (p) {
        out.push(p);
      }
    }
    return out;
  }

  function postAt(k) {
    for (var i = 0; i < ecs.posts.length; i++) {
      if (ecs.posts[i].k === k) {
        return i;
      }
    }
    return -1;
  }

  /** La vue du jeu : la pastille de l'icône ; le réseau qui revient ou s'en va fait redemander le fil ouvert. */
  function echoView(v) {
    ecs.unread = v.echoUnread;
    paintEchoBadge();
    var reach = v.lock !== 'UNLOCKED' ? null : v.airplane ? 'plane' : v.net && v.net.bars > 0 ? 'on' : 'none';
    var changed = ecs.reach !== null && reach !== null && reach !== ecs.reach;
    ecs.reach = reach;
    if (ecs.open && changed) {
      askEcho(0);
    }
  }

  function paintEchoBadge() {
    var n = ecs.unread;
    var text = n === 0 ? '' : n > 99 ? '99+' : String(n);
    var ids = ['echo-badge', 'ec-badge'];
    for (var i = 0; i < ids.length; i++) {
      var badge = $(ids[i]);
      badge.textContent = text;
      badge.classList.toggle('gone', n === 0);
    }
  }

  function askEcho(before) {
    send({ a: 'echoPage', feed: ecs.feed, before: before });
  }

  function openEcho() {
    if (state.screen !== 'home' || ecs.open || oms.open || phs.open || msgs.open || tel.open || ant.open || !state.view
      || state.view.lock !== 'UNLOCKED') {
      return;
    }
    var icon = $('app-echo').querySelector('.app-icon').getBoundingClientRect();
    var box = phoneEl.getBoundingClientRect();
    $('echo').style.transformOrigin =
      Math.round(icon.left - box.left + icon.width / 2) + 'px ' + Math.round(icon.top - box.top + icon.height / 2) + 'px';
    ecs.open = true;
    $('ec-scroll').scrollTop = 0;
    paintEcho();
    phoneEl.classList.add('ec-open');
    paintChrome();
    askEcho(0);
    scheduleLayout();
  }

  function closeEcho() {
    if (!ecs.open) {
      return;
    }
    closeEchoViewer();
    closePicker();
    closeCompose();
    stopThumbWait();
    ecs.open = false;
    ecs.wantKey = '';
    send({ a: 'echoThumbs', posts: [] });
    phoneEl.classList.remove('ec-open');
    paintChrome();
    scheduleLayout();
  }

  function showFeed(feed) {
    if (ecs.feed !== feed) {
      ecs.feed = feed;
      ecs.posts = [];
      ecs.loaded = false;
      ecs.more = false;
      paintEcho();
    }
    $('ec-scroll').scrollTop = 0;
    askEcho(0);
    scheduleLayout(150);
  }

  /** Java appelle window.phone.echo(objet) : voir l'en-tête du fichier. */
  function onEcho(raw) {
    if (!raw || typeof raw !== 'object') {
      return;
    }
    var k = finite(raw.post) ? raw.post : 0;
    if (raw.kind === 'PAGE') {
      echoPage(raw);
    } else if (raw.kind === 'OUTCOME') {
      echoOutcome(raw, k);
    } else if (raw.kind === 'BADGE') {
      ecs.unread = finite(raw.unread) ? Math.max(0, Math.floor(raw.unread)) : 0;
      paintEchoBadge();
      if (ecs.open && ecs.feed === 'MENTIONS' && ecs.unread > 0 && !ecs.viewer && !ecs.compose) {
        askEcho(0); // la mention arrive sous les yeux : montrée, donc vue
      }
    } else if (raw.kind === 'REMOVED') {
      dropPost(k);
    } else if (raw.kind === 'PHOTO_REMOVED') {
      var i = postAt(k);
      if (i >= 0) {
        ecs.posts[i].photo = false;
        ecs.posts[i].thumb = false;
        delete ecs.thumbs[k];
        paintEcho();
      }
      if (ecs.viewer === k) {
        ecs.full = '';
        ecs.fullGone = 'Photo retirée';
        paintEchoViewer();
      }
    } else if (raw.kind === 'THUMB' || raw.kind === 'IMAGE') {
      if (typeof raw.src !== 'string' || raw.src.length > PH_SRC_MAX || !PH_SRC_RE.test(raw.src)) {
        return;
      }
      if (raw.kind === 'IMAGE') {
        if (ecs.viewer !== k || ecs.full === raw.src) {
          return;
        }
        ecs.full = raw.src;
        ecs.fullGone = '';
        paintEchoViewer();
      } else {
        if (ecs.thumbs[k] === raw.src) {
          return; // déjà là : rien à repeindre, aucune mise en page à redemander
        }
        keepThumb(k, raw.src);
        paintPostPhoto(k);
      }
    } else if (raw.kind === 'THUMB_MISSING') {
      if (ecs.thumbGone[k]) {
        return;
      }
      ecs.thumbGone[k] = true;
      paintPostPhoto(k);
    } else if (raw.kind === 'IMAGE_MISSING') {
      if (ecs.viewer !== k || ecs.full) {
        return;
      }
      ecs.fullGone = 'Photo introuvable';
      paintEchoViewer();
    } else {
      return;
    }
    scheduleLayout(150);
  }

  function echoPage(raw) {
    ecs.mayOfficial = raw.mayOfficial === true;
    if (finite(raw.maxText) && raw.maxText >= 1) {
      ecs.maxText = Math.min(EC_TEXT_MAX, Math.floor(raw.maxText));
    }
    if (finite(raw.unread)) {
      ecs.unread = Math.max(0, Math.floor(raw.unread));
      paintEchoBadge();
    }
    paintDraft();
    if (raw.feed !== ecs.feed) {
      return; // la réponse d'un onglet quitté
    }
    ecs.loaded = true;
    if (raw.issue !== 'OK') {
      ecs.off = raw.issue === 'NO_NETWORK';
      if (!ecs.off && EC_ISSUES[raw.issue]) {
        toast(EC_ISSUES[raw.issue]);
      }
      paintEcho();
      return;
    }
    ecs.off = false;
    ecs.thumbGone = {};
    var list = cleanPosts(raw.posts);
    ecs.more = list.length >= EC_PAGE;
    if (finite(raw.before) && raw.before > 0) {
      for (var i = 0; i < list.length; i++) {
        if (postAt(list[i].k) < 0) {
          ecs.posts.push(list[i]);
        }
      }
      if (ecs.posts.length >= EC_MAX_POSTS) {
        ecs.posts.length = EC_MAX_POSTS;
        ecs.more = false;
      }
    } else {
      ecs.posts = list;
    }
    paintEcho();
    if (ecs.viewer && postAt(ecs.viewer) < 0) {
      closeEchoViewer();
    }
    awaitThumb();
  }

  /**
   * Le serveur répond à une publication avant d'avoir fait sa vignette : tant que la mienne la plus récente avec photo
   * n'en a pas, le fil se redemande, EC_THUMB_TRIES fois au plus. Quitter Écho ou lire plus ancien y met fin.
   */
  function awaitThumb() {
    if (ecs.thumbTries <= 0) {
      return;
    }
    var mine = ecs.posts.filter(function (p) { return p.mine && p.photo; })[0];
    if (!mine || mine.thumb) {
      stopThumbWait();
      return;
    }
    clearTimeout(ecs.thumbTimer);
    ecs.thumbTimer = setTimeout(function () {
      ecs.thumbTries--;
      askEcho(0);
    }, EC_THUMB_WAIT_MS);
  }

  function stopThumbWait() {
    clearTimeout(ecs.thumbTimer);
    ecs.thumbTries = 0;
  }

  function echoOutcome(raw, k) {
    var issue = typeof raw.issue === 'string' ? raw.issue : '';
    if (issue === 'NO_NETWORK') {
      ecs.off = true;
    }
    var view = cleanPosts(raw.view)[0];
    if (raw.action === 'POST') {
      echoSent();
      if (issue === 'OK') {
        stopThumbWait();
        ecs.thumbTries = ecs.open && ecs.photo ? EC_THUMB_TRIES : 0;
        clearDraft();
        closePicker();
        closeCompose();
        toast('Publié');
        $('ec-scroll').scrollTop = 0;
        askEcho(0);
      } else {
        // Le brouillon reste : rien n'est perdu, on peut réessayer.
        showAlert('Publication refusée', EC_ISSUES[issue] || EC_ISSUES.REFUSED,
          [{ label: 'OK', strong: true, run: null }]);
      }
    } else if (raw.action === 'LIKE' || raw.action === 'UNLIKE') {
      delete ecs.asked[k];
      var i = postAt(k);
      if (view && i >= 0 && view.k === k) {
        ecs.posts[i] = view;
      } else if (issue === 'NO_SUCH_POST') {
        dropPost(k);
      }
      if (issue !== 'OK' && issue !== 'UNCHANGED') {
        toast(EC_ISSUES[issue] || EC_ISSUES.REFUSED);
      }
    } else if (raw.action === 'DELETE') {
      if (issue === 'OK' || issue === 'NO_SUCH_POST') {
        dropPost(k);
        toast(issue === 'OK' ? 'Publication supprimée' : EC_ISSUES.NO_SUCH_POST);
      } else {
        toast(EC_ISSUES[issue] || EC_ISSUES.REFUSED);
      }
    }
    paintEcho();
  }

  function dropPost(k) {
    var i = postAt(k);
    if (i >= 0) {
      ecs.posts.splice(i, 1);
      delete ecs.thumbs[k];
      paintEcho();
    }
    if (ecs.viewer === k) {
      closeEchoViewer();
      toast(EC_ISSUES.NO_SUCH_POST);
    }
  }

  function keepThumb(k, src) {
    ecs.thumbs[k] = src;
    ecs.thumbOrder = ecs.thumbOrder.filter(function (n) { return n !== k; });
    ecs.thumbOrder.push(k);
    while (ecs.thumbOrder.length > EC_KEEP) {
      delete ecs.thumbs[ecs.thumbOrder.shift()];
    }
  }

  /** « à l'instant », « il y a 5 min », puis l'heure ou la date : l'heure est celle du serveur. */
  function echoWhen(at) {
    if (!at || !state.view) {
      return '';
    }
    var age = nowLocal() - state.view.zoneOffsetSeconds * 1000 - at;
    if (age < 60000) {
      return 'à l’instant';
    }
    if (age < 3600000) {
      return 'il y a ' + Math.floor(age / 60000) + ' min';
    }
    return threadWhen(at);
  }

  function fillPhoto(box, p) {
    clearBox(box);
    var src = ecs.thumbs[p.k];
    if (src) {
      var img = document.createElement('img');
      img.setAttribute('alt', '');
      img.setAttribute('src', src);
      box.appendChild(img);
    } else {
      // La vignette arrive ; sans elle (pas encore faite, ou refusée), la photo entière se demande au toucher.
      box.appendChild(el('span', null, p.thumb && !ecs.thumbGone[p.k] ? 'Chargement…' : 'Toucher pour voir la photo'));
    }
  }

  function paintPostPhoto(k) {
    var box = $('ec-photo-' + k);
    var i = postAt(k);
    if (box && i >= 0) {
      fillPhoto(box, ecs.posts[i]);
    }
  }

  /** Un dessin fixe de la page, recopié de son modèle (#ec-drawings). */
  function drawing(id) {
    var copy = $(id).cloneNode(true);
    copy.removeAttribute('id');
    return copy;
  }

  function postNode(p) {
    var node = el('div', 'ec-post');
    node.id = 'ec-post-' + p.k;
    var head = el('div', 'ec-post-head');
    head.appendChild(el('span', 'ec-name', p.name));
    if (p.verified) {
      var check = el('span', 'ec-check');
      check.setAttribute('aria-label', 'Compte vérifié');
      check.appendChild(drawing('ec-drawing-check'));
      head.appendChild(check);
    }
    head.appendChild(el('span', 'ec-when', echoWhen(p.at)));
    node.appendChild(head);
    node.appendChild(el('div', 'ec-text', p.text));
    if (p.photo) {
      var photo = el('div', 'ec-photo');
      photo.id = 'ec-photo-' + p.k;
      photo.setAttribute('data-k', p.k);
      fillPhoto(photo, p);
      node.appendChild(photo);
    }
    var foot = el('div', 'ec-post-foot');
    var like = el('span', 'ec-like' + (p.liked ? ' on' : ''));
    like.id = 'ec-like-' + p.k;
    like.setAttribute('data-like', p.k);
    like.appendChild(drawing('ec-drawing-heart'));
    like.appendChild(el('span', null, String(p.likes)));
    foot.appendChild(like);
    if (p.mine) {
      var del = el('span', 'ec-del', 'Supprimer');
      del.id = 'ec-del-' + p.k;
      del.setAttribute('data-del', p.k);
      foot.appendChild(del);
    }
    node.appendChild(foot);
    return node;
  }

  function paintEcho() {
    for (var f = 0; f < EC_FEEDS.length; f++) {
      phoneEl.classList.toggle('ec-feed-' + EC_FEEDS[f].toLowerCase(), ecs.feed === EC_FEEDS[f]);
    }
    phoneEl.classList.toggle('ec-waiting', !ecs.loaded);
    phoneEl.classList.toggle('ec-off', ecs.off);
    phoneEl.classList.toggle('ec-none', ecs.loaded && !ecs.off && ecs.posts.length === 0);
    phoneEl.classList.toggle('ec-has-more', ecs.more && !ecs.off && ecs.posts.length > 0);
    setText('ec-empty', EC_EMPTY[ecs.feed]);
    var scroll = $('ec-scroll').scrollTop;
    var box = $('ec-list');
    clearBox(box);
    for (var i = 0; i < ecs.posts.length; i++) {
      box.appendChild(postNode(ecs.posts[i]));
    }
    $('ec-scroll').scrollTop = scroll;
    ecs.wantKey = '';
  }

  /** Les vignettes des publications qu'on voit, seules demandées. */
  function wantThumbs() {
    var ids = [];
    var sc = $('ec-scroll').getBoundingClientRect();
    for (var i = 0; i < ecs.posts.length && ids.length < EC_THUMBS; i++) {
      var p = ecs.posts[i];
      var box = p.thumb && !ecs.thumbs[p.k] && !ecs.thumbGone[p.k] ? $('ec-photo-' + p.k) : null;
      if (box) {
        var r = box.getBoundingClientRect();
        if (r.bottom > sc.top && r.top < sc.bottom) {
          ids.push(p.k);
        }
      }
    }
    var key = ids.join(',');
    if (key !== ecs.wantKey) {
      ecs.wantKey = key;
      send({ a: 'echoThumbs', posts: ids });
    }
  }

  function likePost(k) {
    var i = postAt(k);
    var since = ecs.asked[k];
    if (i < 0 || (since && performance.now() - since < EC_WAIT_MS)) {
      return;
    }
    ecs.asked[k] = performance.now();
    send({ a: 'echoLike', post: k, on: !ecs.posts[i].liked });
  }

  function deletePost(k) {
    showAlert('Supprimer la publication ?', 'Elle disparaîtra pour tout le monde.',
      [{ label: 'Annuler', strong: false, run: null },
        { label: 'Supprimer', danger: true, run: function () { send({ a: 'echoDelete', post: k }); } }]);
  }

  // --- La rédaction ------------------------------------------------------------------------------------------------

  function openCompose(photo) {
    if (!ecs.open || ecs.compose || ecs.viewer) {
      return;
    }
    ecs.compose = true;
    if (photo !== undefined) {
      ecs.photo = photo;
    }
    paintDraft();
    phoneEl.classList.add('ecc-open');
    wantAttached();
    scheduleLayout();
  }

  function closeCompose() {
    if (!ecs.compose) {
      return;
    }
    ecs.compose = false;
    blurDraft();
    phoneEl.classList.remove('ecc-open');
    scheduleLayout();
  }

  function blurDraft() {
    var f = document.activeElement;
    if (f && f.id === 'ec-input') {
      f.blur();
    }
  }

  function sendable() {
    var text = $('ec-input').value;
    return ecs.sending === null && text.length <= ecs.maxText && (text.trim() !== '' || ecs.photo !== '');
  }

  function paintDraft() {
    var n = $('ec-input').value.length;
    setText('ec-counter', n + ' / ' + ecs.maxText);
    $('ec-counter').classList.toggle('over', n > ecs.maxText);
    $('ec-send').classList.toggle('off', !sendable());
    setText('ec-send', ecs.sending !== null ? 'Envoi…' : 'Publier');
    phoneEl.classList.toggle('ec-attached', ecs.photo !== '');
    phoneEl.classList.toggle('ec-may-official', ecs.mayOfficial);
    phoneEl.classList.toggle('ec-as-official', ecs.mayOfficial && ecs.official);
    setText('ec-pick', ecs.photo ? 'Changer de photo' : 'Ajouter une photo');
    var img = $('ec-attach-img');
    var src = ecs.photo ? phs.images[ecs.photo] || '' : '';
    if (!src) {
      img.removeAttribute('src');
    } else if (img.getAttribute('src') !== src) {
      img.setAttribute('src', src);
    }
    img.classList.toggle('gone', !src);
    setText('ec-attach-note', src || !ecs.photo ? ''
      : phs.removed[ecs.photo] || phs.missing[ecs.photo] ? 'Photo introuvable' : 'Chargement…');
  }

  function onEchoInput() {
    paintDraft();
  }

  function wantAttached() {
    if (ecs.photo && !phs.images[ecs.photo]) {
      send({ a: 'photoWant', ids: [ecs.photo] });
    }
  }

  function sendPost() {
    if (!sendable()) {
      return;
    }
    ecs.sending = setTimeout(function () {
      ecs.sending = null;
      paintDraft();
      toast('Pas de réponse : réessaie.');
    }, EC_WAIT_MS);
    send({ a: 'echoPost', text: $('ec-input').value, photo: ecs.photo, official: ecs.mayOfficial && ecs.official });
    paintDraft();
  }

  function echoSent() {
    if (ecs.sending !== null) {
      clearTimeout(ecs.sending);
      ecs.sending = null;
      paintDraft();
    }
  }

  /** « Publier sur Écho » dans la visionneuse de Photos : Écho s'ouvre sur la rédaction, la photo jointe. */
  function publishPhoto() {
    var id = phs.viewer;
    if (!id || phs.removed[id]) {
      return;
    }
    closePhotos();
    openEcho();
    openCompose(id);
  }

  // --- Le choix d'une photo de la galerie --------------------------------------------------------------------------

  function openPicker() {
    if (!ecs.compose || ecs.picker) {
      return;
    }
    ecs.picker = true;
    ecs.pickKey = '';
    blurDraft();
    $('ec-pick-scroll').scrollTop = 0;
    paintPicker();
    phoneEl.classList.add('ecp-open');
    send({ a: 'photoList' });
    scheduleLayout();
  }

  function closePicker() {
    if (!ecs.picker) {
      return;
    }
    ecs.picker = false;
    phoneEl.classList.remove('ecp-open');
    scheduleLayout();
  }

  function paintPicker() {
    phoneEl.classList.toggle('ec-pick-none', phs.loaded && phs.photos.length === 0);
    var box = $('ec-pick-grid');
    while (box.children.length > phs.photos.length) {
      box.removeChild(box.lastChild);
    }
    for (var i = 0; i < phs.photos.length; i++) {
      var cell = box.children[i];
      if (!cell) {
        cell = el('div', 'ph-cell');
        cell.id = 'ec-pick-' + i;
        cell.appendChild(document.createElement('img'));
        cell.firstChild.setAttribute('alt', '');
        box.appendChild(cell);
      }
      cell.setAttribute('data-photo', phs.photos[i].id);
      fillCell(cell, phs.photos[i]);
    }
  }

  function wantPicker() {
    var ids = [];
    var sc = $('ec-pick-scroll').getBoundingClientRect();
    var cells = $('ec-pick-grid').children;
    for (var i = 0; i < cells.length && ids.length < PH_WANT; i++) {
      var r = cells[i].getBoundingClientRect();
      var id = cells[i].getAttribute('data-photo');
      if (r.bottom > sc.top && r.top < sc.bottom && id && !phs.images[id] && !phs.missing[id] && !phs.removed[id]) {
        ids.push(id);
      }
    }
    var key = ids.join(',');
    if (key !== ecs.pickKey) {
      ecs.pickKey = key;
      send({ a: 'photoWant', ids: ids });
    }
  }

  /** Un état des photos est arrivé : le choix et la photo jointe le suivent. */
  function echoPhotos() {
    if (!ecs.open) {
      return;
    }
    if (ecs.picker) {
      paintPicker();
    }
    if (ecs.compose) {
      paintDraft();
    }
  }

  // --- La photo en entier ------------------------------------------------------------------------------------------

  function openEchoViewer(k) {
    var i = postAt(k);
    if (ecs.viewer || i < 0 || !ecs.posts[i].photo) {
      return;
    }
    ecs.viewer = k;
    ecs.full = '';
    ecs.fullGone = '';
    paintEchoViewer();
    phoneEl.classList.add('ecv-open');
    paintChrome();
    send({ a: 'echoFull', post: k });
    scheduleLayout();
  }

  function closeEchoViewer() {
    if (!ecs.viewer) {
      return;
    }
    ecs.viewer = 0;
    ecs.full = '';
    phoneEl.classList.remove('ecv-open');
    $('ec-vimg').removeAttribute('src');
    send({ a: 'echoFull', post: 0 });
    paintChrome();
    scheduleLayout();
  }

  function paintEchoViewer() {
    var img = $('ec-vimg');
    if (ecs.full) {
      img.setAttribute('src', ecs.full);
    } else {
      img.removeAttribute('src');
    }
    img.classList.toggle('gone', !ecs.full);
    var note = ecs.full ? '' : ecs.fullGone || 'Chargement…';
    setText('ec-vnote', note);
    $('ec-vnote').style.display = note ? 'block' : 'none';
  }

  // --- Gestes, touches, mise en page -------------------------------------------------------------------------------

  function echoTap(t) {
    if (t.closest('#home-bar')) {
      closeEcho();
      return;
    }
    if (ecs.viewer) {
      if (t.closest('#ec-vback')) {
        closeEchoViewer();
      }
    } else if (ecs.picker) {
      pickerTap(t);
    } else if (ecs.compose) {
      composeTap(t);
    } else {
      feedTap(t);
    }
  }

  function pickerTap(t) {
    if (t.closest('#ec-pick-cancel')) {
      closePicker();
      return;
    }
    var cell = t.closest('.ph-cell');
    if (cell && cell.getAttribute('data-photo')) {
      ecs.photo = cell.getAttribute('data-photo');
      closePicker();
      paintDraft();
      wantAttached();
    }
  }

  function composeTap(t) {
    if (t.closest('#ec-cancel')) {
      echoSent();
      clearDraft();
      closeCompose();
    } else if (t.closest('#ec-send')) {
      sendPost();
    } else if (t.closest('#ec-pick')) {
      openPicker();
    } else if (t.closest('#ec-unpick')) {
      ecs.photo = '';
      paintDraft();
      scheduleLayout(150);
    } else if (t.closest('#ec-official')) {
      ecs.official = !ecs.official;
      paintDraft();
    } else if (!t.closest('textarea')) {
      blurDraft();
    }
  }

  function feedTap(t) {
    if (t.closest('#ec-close')) {
      closeEcho();
      return;
    }
    if (t.closest('#ec-new')) {
      openCompose();
      return;
    }
    if (t.closest('#ec-refresh')) {
      $('ec-scroll').scrollTop = 0;
      askEcho(0);
      return;
    }
    if (t.closest('#ec-more')) {
      if (ecs.posts.length > 0) {
        stopThumbWait(); // redemander depuis le haut perdrait les publications précédentes
        askEcho(ecs.posts[ecs.posts.length - 1].k);
      }
      return;
    }
    for (var i = 0; i < EC_FEEDS.length; i++) {
      if (t.closest('#ec-tab-' + EC_FEEDS[i].toLowerCase())) {
        showFeed(EC_FEEDS[i]);
        return;
      }
    }
    var like = t.closest('[data-like]');
    var del = t.closest('[data-del]');
    var photo = t.closest('.ec-photo');
    if (like) {
      likePost(Number(like.getAttribute('data-like')));
    } else if (del) {
      deletePost(Number(del.getAttribute('data-del')));
    } else if (photo) {
      openEchoViewer(Number(photo.getAttribute('data-k')));
    }
  }

  /** Entrée dans le texte passe à la ligne : en jeu, la touche arrive à la page par le jeu, qui ne l'écrit pas. */
  function echoKey(e) {
    var c = e.keyCode || e.which || 0;
    var input = ecs.open ? $('ec-input') : null;
    if (!ecs.compose || ecs.picker || phoneEl.classList.contains('alert-open') || call.shown
      || document.activeElement !== input || !(e.key === 'Enter' || c === 13)) {
      return false;
    }
    e.preventDefault();
    if (input.value.length < input.maxLength) {
      input.setRangeText('\n', input.selectionStart, input.selectionEnd, 'end');
      paintDraft();
    }
    return true;
  }

  function echoRects(add) {
    var i;
    if (ecs.viewer) {
      add('ec-vback');
    } else if (ecs.picker) {
      add('ec-pick-cancel');
      var ps = $('ec-pick-scroll').getBoundingClientRect();
      var pclip = { left: ps.left, top: ps.top, right: ps.right, bottom: ps.bottom };
      var cells = $('ec-pick-grid').children;
      for (i = 0; i < cells.length; i++) {
        add(cells[i].id, pclip);
      }
      wantPicker();
    } else if (ecs.compose) {
      var ids = ['ec-cancel', 'ec-send', 'ec-input', 'ec-pick', 'ec-unpick', 'ec-official'];
      for (i = 0; i < ids.length; i++) {
        add(ids[i]);
      }
    } else {
      var head = ['ec-close', 'ec-refresh', 'ec-new', 'ec-tab-all', 'ec-tab-mentions', 'ec-tab-mine'];
      for (i = 0; i < head.length; i++) {
        add(head[i]);
      }
      var sc = $('ec-scroll').getBoundingClientRect();
      var clip = { left: sc.left, top: sc.top, right: sc.right, bottom: sc.bottom };
      var zones = $('ec-list').querySelectorAll('[id^="ec-like-"], [id^="ec-del-"], [id^="ec-photo-"]');
      for (i = 0; i < zones.length; i++) {
        add(zones[i].id, clip);
      }
      add('ec-more', clip);
      wantThumbs();
    }
    add('home-bar');
  }

  // ------------------------------------------------------------------------------------------- Application Photos (T4, tâche 6)

  // Java appelle window.phone.photos(objet) à chaque état des photos : GALLERY {photos: [{id, at, selfie}]} (la plus
  // récente en tête, au plus PH_MAX), IMAGE {id, src} (src : data:image/jpeg;base64, ce que le serveur a envoyé, jamais
  // une adresse), MISSING {id} (le serveur ne la donne pas), REMOVED {id} (retirée par l'équipe). La page demande ce
  // qu'elle montre : {"a":"photoList"} (la galerie), {"a":"photoWant","ids":[...]} (les vignettes visibles, au plus
  // PH_WANT, la plus utile d'abord ; Java en demande trois à la fois au serveur), {"a":"photoDelete","id":"<uuid>"}.
  // {"a":"cameraOpen"} ferme l'écran du téléphone et ouvre le viseur du jeu (la session reste ouverte). Rien n'est décidé
  // ici : le serveur juge le droit de voir et de supprimer.
  var PH_MAX = 2000; // le plafond du paquet de galerie (le serveur en donne 200 au départ : galleryMax)
  var PH_WANT = 24;
  var PH_KEEP = 40; // images gardées dans la page (les plus récemment vues)
  var PH_SRC_RE = /^data:image\/jpeg;base64,[A-Za-z0-9+\/]+={0,2}$/;
  var PH_SRC_MAX = 1400000;

  var phs = {
    open: false,
    loaded: false, // une galerie est arrivée
    photos: [], // [{id, at, selfie}]
    images: {}, // id -> data:...
    order: [], // ids des images gardées, la plus récente en dernier
    missing: {}, // id -> true
    removed: {}, // id -> true
    saving: 0, // l'instant du dernier « Enregistrer » (l'issue arrive par la galerie ou par un refus)
    viewer: null, // l'id ouvert dans la visionneuse
    wantKey: '',
    videos: {}, // id -> {fps, n} : les photos qui sont des vidéos (l'image montrée est leur affiche)
    vframes: {}, // id -> [data:...] : les images d'une vidéo, reçues à la demande (« Lire la vidéo »)
    vplay: null, // {id, i, timer} : la lecture en cours
    vwant: '' // la vidéo dont on attend les images pour la lire
  };
  var PH_VIDEO_FRAMES = 1800;

  function cleanPhotos(list) {
    var out = [];
    list = Array.isArray(list) ? list : [];
    for (var i = 0; i < list.length && out.length < PH_MAX; i++) {
      var p = list[i];
      if (p && typeof p === 'object' && typeof p.id === 'string' && UUID_RE_ANY.test(p.id)) {
        out.push({ id: p.id.toLowerCase(), at: finite(p.at) ? Math.max(0, p.at) : 0, selfie: p.selfie === true });
      }
    }
    return out;
  }

  /** Java appelle window.phone.photos(objet) : voir l'en-tête de cette section. */
  function onPhotos(raw) {
    if (!raw || typeof raw !== 'object') {
      return;
    }
    var id = typeof raw.id === 'string' && UUID_RE_ANY.test(raw.id) ? raw.id.toLowerCase() : '';
    if (raw.kind === 'GALLERY') {
      phs.photos = cleanPhotos(raw.photos);
      phs.loaded = true;
      var live = {};
      for (var i = 0; i < phs.photos.length; i++) {
        live[phs.photos[i].id] = true;
      }
      if (phs.viewer && !live[phs.viewer] && !phs.removed[phs.viewer]) {
        closeViewer(); // supprimée d'ici : la visionneuse se ferme (retirée par l'équipe, elle le dit et reste)
      }
      paintPhotos();
      if (phs.saving && performance.now() - phs.saving < 4000) {
        phs.saving = 0;
        toast('Photo enregistrée');
      }
      if (msgs.thread) {
        paintThread(false); // « Enregistrer » devient « Enregistrée »
      }
    } else if (raw.kind === 'VIDEO' && id) {
      onVideoFrames(id, raw);
    } else if (raw.kind === 'IMAGE' && id) {
      if (typeof raw.src === 'string' && raw.src.length <= PH_SRC_MAX && PH_SRC_RE.test(raw.src)) {
        if (raw.video && typeof raw.video === 'object' && finite(raw.video.fps) && finite(raw.video.n)) {
          phs.videos[id] = { fps: Math.max(1, Math.min(30, Math.round(raw.video.fps))),
            n: Math.max(1, Math.min(PH_VIDEO_FRAMES, Math.round(raw.video.n))) };
        }
        if (phs.images[id] === raw.src) {
          return; // déjà là : rien à repeindre, aucune mise en page à redemander
        }
        keepImage(id, raw.src);
        delete phs.missing[id];
        paintCell(id);
        refreshThreadPhotos();
        if (phs.viewer === id) {
          paintViewer();
        }
      }
    } else if (raw.kind === 'MISSING' && id) {
      phs.missing[id] = true;
      paintCell(id);
      refreshThreadPhotos();
      if (phs.viewer === id) {
        paintViewer();
      }
    } else if (raw.kind === 'REMOVED' && id) {
      phs.removed[id] = true;
      delete phs.images[id];
      delete phs.videos[id];
      delete phs.vframes[id];
      phs.order = phs.order.filter(function (k) { return k !== id; });
      if (phs.viewer === id) {
        paintViewer(); // « Photo retirée par l'équipe » ; la galerie à jour suit
      }
      if (msgs.thread) {
        paintThread(false); // la bulle dit « Photo retirée », « Enregistrer » disparaît
      }
    } else if (raw.kind === 'OUTCOME') {
      // L'issue d'un enregistrement refusé (galerie pleine) : seulement si l'on vient d'en demander un.
      if (phs.saving && performance.now() - phs.saving < 4000) {
        phs.saving = 0;
        if (raw.outcome === 'PLAYER_FULL') {
          toast('Galerie pleine');
        }
      }
    }
    echoPhotos();
    mxPhotos();
    scheduleLayout(150);
  }

  function keepImage(id, src) {
    phs.images[id] = src;
    phs.order = phs.order.filter(function (k) { return k !== id; });
    phs.order.push(id);
    while (phs.order.length > PH_KEEP) {
      var old = phs.order.shift();
      if (old !== phs.viewer) {
        delete phs.images[old];
      } else {
        phs.order.push(old);
        break;
      }
    }
  }

  function cellOf(id) {
    for (var i = 0; i < phs.photos.length; i++) {
      if (phs.photos[i].id === id) {
        return $('ph-cell-' + i);
      }
    }
    return null;
  }

  function fillCell(cell, p) {
    var img = cell.querySelector('img');
    var src = phs.images[p.id];
    if (src) {
      if (img.getAttribute('src') !== src) {
        img.setAttribute('src', src);
      }
      img.style.visibility = 'visible';
    } else {
      img.removeAttribute('src');
      img.style.visibility = 'hidden';
    }
    cell.classList.toggle('ph-miss', phs.missing[p.id] === true && !src);
    var vtag = cell.querySelector('.ph-vtag');
    if (phs.videos[p.id] && !vtag) {
      cell.appendChild(el('span', 'ph-tag ph-vtag', 'Vidéo'));
    } else if (!phs.videos[p.id] && vtag) {
      cell.removeChild(vtag);
    }
  }

  /**
   * Des images d'une vidéo (Java les envoie par lots à la demande) : {kind: 'VIDEO', id, from, frames: [data:...]}. Une
   * image qui n'est pas un JPEG en data: est jetée ; la lecture part quand toutes sont là.
   */
  function onVideoFrames(id, raw) {
    var info = phs.videos[id];
    var list = Array.isArray(raw.frames) ? raw.frames : [];
    if (!info || !finite(raw.from) || raw.from < 0 || raw.from > PH_VIDEO_FRAMES || list.length > 64) {
      return;
    }
    var have = phs.vframes[id] || [];
    if (raw.from !== have.length) {
      return; // un lot hors de l'ordre : la lecture se redemande
    }
    for (var i = 0; i < list.length && have.length < info.n; i++) {
      if (typeof list[i] === 'string' && list[i].length <= PH_SRC_MAX && PH_SRC_RE.test(list[i])) {
        have.push(list[i]);
      }
    }
    phs.vframes[id] = have;
    if (phs.vwant === id && have.length >= info.n) {
      phs.vwant = '';
      startVideo(id);
    } else if (phs.viewer === id) {
      paintViewer();
    }
  }

  function startVideo(id) {
    var info = phs.videos[id];
    var frames = phs.vframes[id];
    if (!info || !frames || frames.length < 2 || phs.viewer !== id) {
      return;
    }
    stopVideo();
    var play = { id: id, i: 0, timer: null };
    phs.vplay = play;
    var step = function () {
      if (phs.vplay !== play) {
        return;
      }
      if (play.i >= frames.length) {
        stopVideo();
        return;
      }
      $('pv-img').setAttribute('src', frames[play.i]);
      play.i++;
      play.timer = setTimeout(step, Math.round(1000 / info.fps));
    };
    step();
    paintViewer();
  }

  /** Arrête la lecture ; l'affiche (première image) revient. */
  function stopVideo() {
    var play = phs.vplay;
    if (!play) {
      return;
    }
    clearTimeout(play.timer);
    phs.vplay = null;
    if (phs.viewer === play.id && phs.images[play.id]) {
      $('pv-img').setAttribute('src', phs.images[play.id]);
    }
    if (phs.viewer) {
      paintViewer();
    }
  }

  /** « Lire la vidéo » : les images sont demandées une fois, puis la lecture part ; un second geste l'arrête. */
  function playVideo() {
    var id = phs.viewer;
    var info = id ? phs.videos[id] : null;
    if (!info || phs.removed[id]) {
      return;
    }
    if (phs.vplay) {
      stopVideo();
      return;
    }
    var have = phs.vframes[id];
    if (have && have.length >= info.n) {
      startVideo(id);
    } else {
      phs.vwant = id;
      send({ a: 'videoPlay', id: id });
      paintViewer();
    }
  }

  function paintCell(id) {
    var cell = cellOf(id);
    if (cell) {
      for (var i = 0; i < phs.photos.length; i++) {
        if (phs.photos[i].id === id) {
          fillCell(cell, phs.photos[i]);
        }
      }
    }
  }

  function paintPhotos() {
    phoneEl.classList.toggle('ph-waiting', !phs.loaded);
    phoneEl.classList.toggle('ph-none', phs.loaded && phs.photos.length === 0);
    var box = $('ph-grid');
    // Les cellules déjà là sont gardées : seule la différence se refait (un défilement ne doit pas sauter).
    while (box.children.length > phs.photos.length) {
      box.removeChild(box.lastChild);
    }
    for (var i = 0; i < phs.photos.length; i++) {
      var p = phs.photos[i];
      var cell = box.children[i];
      if (!cell) {
        cell = el('div', 'ph-cell');
        cell.id = 'ph-cell-' + i;
        cell.appendChild(document.createElement('img'));
        cell.firstChild.setAttribute('alt', '');
        box.appendChild(cell);
      }
      cell.setAttribute('data-photo', p.id);
      var tag = cell.querySelector('.ph-tag');
      if (p.selfie && !tag) {
        cell.appendChild(el('span', 'ph-tag', 'Selfie'));
      } else if (!p.selfie && tag) {
        cell.removeChild(tag);
      }
      fillCell(cell, p);
    }
    var n = phs.photos.length;
    setText('ph-count', n === 1 ? '1 photo' : n + ' photos');
  }

  function openPhotos() {
    if (state.screen !== 'home' || phs.open || ecs.open || oms.open || msgs.open || tel.open || ant.open || !state.view
      || state.view.lock !== 'UNLOCKED') {
      return;
    }
    var icon = $('app-photos').querySelector('.app-icon').getBoundingClientRect();
    var box = phoneEl.getBoundingClientRect();
    $('photos').style.transformOrigin =
      Math.round(icon.left - box.left + icon.width / 2) + 'px ' + Math.round(icon.top - box.top + icon.height / 2) + 'px';
    phs.open = true;
    phs.wantKey = '';
    $('ph-scroll').scrollTop = 0;
    paintPhotos();
    phoneEl.classList.add('ph-open');
    paintChrome();
    send({ a: 'photoList' });
    scheduleLayout();
  }

  function closePhotos() {
    if (!phs.open) {
      return;
    }
    closeViewer();
    phs.open = false;
    phs.wantKey = '';
    phoneEl.classList.remove('ph-open');
    paintChrome();
    scheduleLayout();
  }

  /** « Appareil photo » : l'écran se ferme, le viseur du jeu prend la suite (déverrouillé, depuis l'accueil seulement). */
  function openCamera() {
    if (state.screen !== 'home' || !state.view || state.view.lock !== 'UNLOCKED' || phs.open || msgs.open || tel.open
      || ant.open || phoneEl.classList.contains('alert-open')) {
      return;
    }
    send({ a: 'cameraOpen' });
  }

  function openViewer(id) {
    if (!phs.open || phs.viewer) {
      return;
    }
    phs.viewer = id;
    phs.wantKey = '';
    paintViewer();
    phoneEl.classList.add('pv-open');
    paintChrome();
    wantVisible();
    scheduleLayout();
  }

  function closeViewer() {
    if (!phs.viewer) {
      return;
    }
    stopVideo();
    phs.vwant = '';
    phs.viewer = null;
    phs.wantKey = '';
    phoneEl.classList.remove('pv-open');
    $('pv-img').removeAttribute('src');
    paintChrome();
    scheduleLayout();
  }

  function paintViewer() {
    var id = phs.viewer;
    if (!id) {
      return;
    }
    var p = null;
    for (var i = 0; i < phs.photos.length; i++) {
      if (phs.photos[i].id === id) {
        p = phs.photos[i];
      }
    }
    var img = $('pv-img');
    var note = $('pv-note');
    var removed = phs.removed[id] === true;
    $('pv-delete').classList.toggle('gone', removed);
    $('pv-share').classList.toggle('gone', removed);
    $('pv-echo').classList.toggle('gone', removed);
    setText('pv-title', p ? (p.selfie ? 'Selfie · ' : phs.videos[id] ? 'Vidéo · ' : '') + threadWhen(p.at) : '');
    var playable = !removed && !!phs.videos[id] && !!phs.images[id];
    $('pv-play').classList.toggle('gone', !playable);
    setText('pv-play', phs.vplay ? 'Arrêter' : phs.vwant === id ? 'Chargement…' : 'Lire la vidéo');
    if (removed) {
      img.classList.add('gone');
      img.removeAttribute('src');
      setText('pv-note', "Photo retirée par l'équipe");
    } else if (phs.images[id]) {
      img.classList.remove('gone');
      if (!phs.vplay) {
        img.setAttribute('src', phs.images[id]);
      }
      setText('pv-note', '');
    } else if (phs.missing[id]) {
      img.classList.add('gone');
      img.removeAttribute('src');
      setText('pv-note', 'Photo introuvable');
    } else {
      img.classList.add('gone');
      img.removeAttribute('src');
      setText('pv-note', 'Chargement…');
    }
    note.style.display = note.textContent ? 'block' : 'none';
  }

  function deletePhoto() {
    var id = phs.viewer;
    if (!id || phs.removed[id]) {
      return;
    }
    showAlert('Supprimer la photo ?', 'Elle sera retirée de ce téléphone.',
      [{ label: 'Annuler', strong: false, run: null },
        { label: 'Supprimer', danger: true, run: function () {
          send({ a: 'photoDelete', id: id });
          closeViewer();
        } }]);
  }

  /** Les vignettes qu'on voit (au plus PH_WANT), ou la photo de la visionneuse : seules celles-là sont demandées. */
  function wantVisible() {
    var ids = [];
    if (phs.viewer) {
      ids.push(phs.viewer);
    } else if (phs.open) {
      var sc = $('ph-scroll').getBoundingClientRect();
      var cells = $('ph-grid').children;
      for (var i = 0; i < cells.length && ids.length < PH_WANT; i++) {
        var r = cells[i].getBoundingClientRect();
        if (r.bottom > sc.top && r.top < sc.bottom) {
          var id = cells[i].getAttribute('data-photo');
          if (id && !phs.images[id] && !phs.missing[id] && !phs.removed[id]) {
            ids.push(id);
          }
        }
      }
    }
    var key = ids.join(',');
    if (key !== phs.wantKey) {
      phs.wantKey = key;
      send({ a: 'photoWant', ids: ids });
    }
  }

  function photosRects(add) {
    if (phs.viewer) {
      add('pv-back');
      if (!$('pv-delete').classList.contains('gone')) {
        add('pv-delete');
      }
      if (!$('pv-play').classList.contains('gone')) {
        add('pv-play');
      }
      if (!$('pv-share').classList.contains('gone')) {
        add('pv-share');
      }
      if (!$('pv-echo').classList.contains('gone')) {
        add('pv-echo');
      }
      add('home-bar');
      return;
    }
    add('ph-close');
    var sc = $('ph-scroll').getBoundingClientRect();
    var clip = { left: sc.left, top: sc.top, right: sc.right, bottom: sc.bottom };
    var cells = $('ph-grid').children;
    for (var i = 0; i < cells.length; i++) {
      add(cells[i].id, clip);
    }
    add('home-bar');
    wantVisible();
  }

  function photosTap(t) {
    if (t.closest('#home-bar')) {
      closePhotos();
      return;
    }
    if (phs.viewer) {
      if (t.closest('#pv-back')) {
        closeViewer();
      } else if (t.closest('#pv-play')) {
        playVideo();
      } else if (t.closest('#pv-delete')) {
        deletePhoto();
      } else if (t.closest('#pv-share')) {
        sharePhoto();
      } else if (t.closest('#pv-echo')) {
        publishPhoto();
      }
      return;
    }
    if (t.closest('#ph-close')) {
      closePhotos();
      return;
    }
    var cell = t.closest('.ph-cell');
    if (cell && cell.getAttribute('data-photo')) {
      openViewer(cell.getAttribute('data-photo'));
    }
  }

  // ------------------------------------------------------------------------------------------- Mise en page envoyée

  var layoutTimer = null;
  var lastLayout = '';

  var layoutDue = 0;

  /**
   * Envoie la mise en page après {@code delay} ms. Une mise en page déjà prévue plus tard (la fin d'une animation
   * d'écran) n'est jamais avancée : sinon un carnet ou un état reçu pendant l'ouverture d'une appli ferait mesurer des
   * boîtes à mi-animation (lot T3, tâche 4b).
   */
  function scheduleLayout(delay) {
    var d = delay === undefined ? LAYOUT_DELAY_MS : delay;
    var due = performance.now() + d;
    if (layoutTimer !== null && due < layoutDue) {
      return;
    }
    clearTimeout(layoutTimer);
    layoutDue = due;
    layoutTimer = setTimeout(function () {
      layoutTimer = null;
      sendLayout();
    }, d);
  }

  function visibleIn(el, clip) {
    var r = el.getBoundingClientRect();
    var x1 = Math.max(r.left, clip.left);
    var y1 = Math.max(r.top, clip.top);
    var x2 = Math.min(r.right, clip.right);
    var y2 = Math.min(r.bottom, clip.bottom);
    if (x2 - x1 < 1 || y2 - y1 < 1) {
      return null;
    }
    return [Math.round(x1), Math.round(y1), Math.round(x2 - x1), Math.round(y2 - y1)];
  }

  /** Les éléments que l'on peut toucher dans l'écran du dessus, avec leur boîte visible en px CSS. */
  function collectRects() {
    var rects = {};
    var view = { left: 0, top: 0, right: window.innerWidth, bottom: window.innerHeight };
    function add(id, clip) {
      var el = $(id);
      var r = el ? visibleIn(el, clip || view) : null;
      if (r) {
        rects[id] = r;
      }
    }
    var i;
    if (phoneEl.classList.contains('alert-open')) {
      add('alert-0');
      if (!$('alert-1').classList.contains('gone')) {
        add('alert-1');
      }
      return rects;
    }
    if (phoneEl.classList.contains('call-open')) {
      callRects(add);
      return rects;
    }
    add('status-bars');
    if (islandCall()) {
      add('island');
    }
    if (msgs.open) {
      msgRects(add);
      return rects;
    }
    if (phs.open) {
      photosRects(add);
      return rects;
    }
    if (ecs.open) {
      echoRects(add);
      return rects;
    }
    if (oms.open) {
      shadowRects(add);
      return rects;
    }
    if (mi.open) {
      miRects(add);
      return rects;
    }
    if (tel.open && share.open) {
      shareRects(add);
      return rects;
    }
    if (tel.open) {
      telRects(add);
      if (!tel.form) {
        add('home-bar');
      }
      return rects;
    }
    if (ant.open && !ant.quiet) {
      antennaRects(add);
      add('home-bar');
      return rects;
    }
    if (phoneEl.classList.contains('sim-open')) {
      var ss = $('sim-scroll').getBoundingClientRect();
      var simClip = { left: ss.left, top: ss.top, right: ss.right, bottom: ss.bottom };
      add('sim-close');
      if (!$('sim-remove-group').classList.contains('gone')) {
        add('sim-remove', simClip);
      }
      if (!$('sim-pay-group').classList.contains('gone')) {
        add('sim-pay', simClip);
      }
      var simRows = $('simsheet').querySelectorAll('[id^="sim-choice-"], [id^="request-"]');
      for (i = 0; i < simRows.length; i++) {
        add(simRows[i].id, simClip);
      }
      if (!$('sim-request').classList.contains('disabled')) {
        add('sim-request', simClip);
      }
      return rects;
    }
    var entry = activeEntry();
    if (entry) {
      if (!(entry === 'lock' && lockedOut())) {
        for (i = 0; i <= 9; i++) {
          add('key-' + i);
        }
        add('key-back');
      }
      if (entry === 'sheet') {
        add('sheet-cancel');
      } else if (state.screen === 'setup') {
        add('setup-back');
      } else if (state.screen === 'lock') {
        if (phoneEl.classList.contains('sos-open')) {
          add('sos-17');
          add('sos-15');
          add('sos-cancel');
        } else {
          add('lock-sos');
        }
      }
    } else if (state.screen === 'setup' || state.screen === 'ready') {
      var step = wizardStep();
      var ids = step === 'hello' ? ['wz-start']
        : step === 'quick' ? ['wz-quick-back', 'wz-quick-next']
          : step === 'wallpaper' ? ['wz-wp-back', 'wz-wp-aube', 'wz-wp-lagon', 'wz-wp-jungle', 'wz-wp-nuit', 'wz-wp-next']
            : step === 'ready' ? ['wz-done-start'] : [];
      for (i = 0; i < ids.length; i++) {
        add(ids[i]);
      }
    } else if (state.screen === 'home') {
      add('app-phone');
      add('app-messages');
      add('app-settings');
      add('app-photos');
      add('app-camera');
      add('app-echo');
      add('app-shadow');
      add('app-store');
      add('app-ads'); // sans boîte tant que l'icône est cachée
      add('app-map');
      add('app-notes');
      add('app-town');
      if (!$('app-antenna').classList.contains('gone')) {
        add('app-antenna');
      }
    } else if (state.screen === 'settings') {
      var sc = $('settings-scroll').getBoundingClientRect();
      var clip = { left: sc.left, top: $('nav').getBoundingClientRect().bottom, right: sc.right, bottom: sc.bottom };
      var rows = $('settings').querySelectorAll('[id^="row-"]');
      for (i = 0; i < rows.length; i++) {
        add(rows[i].id, clip);
      }
      for (i = 0; i < WALLPAPERS.length; i++) {
        add('wp-' + WALLPAPERS[i], clip);
      }
    }
    if (entry !== 'sheet') {
      add('home-bar');
    }
    return rects;
  }

  function sendLayout() {
    var rects = collectRects();
    var key = JSON.stringify(rects);
    if (key === lastLayout) {
      return;
    }
    lastLayout = key;
    send({ a: 'layout', rects: rects });
    reportTextFocus(); // un champ caché sans perdre la main ne doit pas garder la saisie
  }

  // ------------------------------------------------------------------------------------------- Gestes

  function onTap(e) {
    var t = e.target;
    var key = t.closest('.key');
    if (key && key.hasAttribute('data-k')) {
      flash(key);
      press(key.getAttribute('data-k'));
      return;
    }
    if (t.closest('#alert-0')) {
      alertButton(0);
      return;
    }
    if (t.closest('#alert-1')) {
      alertButton(1);
      return;
    }
    if (phoneEl.classList.contains('alert-open')) {
      return;
    }
    if (phoneEl.classList.contains('call-open')) {
      callTap(t);
      return;
    }
    if (sosTap(t)) {
      return;
    }
    if (t.closest('#island')) {
      backToCall();
      return;
    }
    if (wizardTap(t)) {
      return;
    }
    if (msgs.open) {
      msgTap(t);
      return;
    }
    if (phs.open) {
      photosTap(t);
      return;
    }
    if (ecs.open) {
      echoTap(t);
      return;
    }
    if (oms.open) {
      shadowTap(t);
      return;
    }
    if (mi.open) {
      miTap(t);
      return;
    }
    if (tel.open) {
      telTap(t);
      return;
    }
    if (ant.open && !ant.quiet) {
      if (t.closest('#home-bar')) {
        closeAntenna(true);
      } else {
        antennaTap(t);
      }
      return;
    }
    if (phoneEl.classList.contains('sim-open')) {
      simTap(t);
      return;
    }
    if (t.closest('#sheet-cancel')) {
      if (!state.pending) {
        closeSheet();
      }
      return;
    }
    if (t.closest('#home-bar')) {
      closeSettings();
      return;
    }
    if (t.closest('#app-settings')) {
      openSettings();
      return;
    }
    if (t.closest('#app-phone')) {
      openTel();
      return;
    }
    if (t.closest('#app-messages')) {
      openMsg();
      return;
    }
    if (t.closest('#app-shadow')) {
      openShadow();
      return;
    }
    var mini = t.closest('#app-store, #app-ads, #app-map, #app-notes, #app-town');
    if (mini) {
      openMini(mini.id.slice(4));
      return;
    }
    if (t.closest('#app-photos')) {
      openPhotos();
      return;
    }
    if (t.closest('#app-camera')) {
      openCamera();
      return;
    }
    if (t.closest('#app-echo')) {
      openEcho();
      return;
    }
    if (t.closest('#app-antenna')) {
      // L'appli s'ouvre et attend la vue du serveur ; un refus (NO_NETWORK) la referme. Grisée (d'après la vue du
      // serveur) : le geste part sans animation, seul le message « Pas de réseau. » répond (tâche 15).
      openAntennaApp($('app-antenna').classList.contains('off'));
      return;
    }
    if (state.screen !== 'settings' || phoneEl.classList.contains('sheet-open') || !state.view) {
      return;
    }
    var thumb = t.closest('.thumb');
    if (thumb) {
      var id = thumb.getAttribute('data-wp');
      if (WALLPAPERS.indexOf(id) >= 0 && id !== state.view.wallpaper) {
        send({ a: 'wallpaper', id: id });
      }
      return;
    }
    if (t.closest('#row-sim')) {
      openSim();
      return;
    }
    if (t.closest('#row-airplane')) {
      var on = !state.view.airplane;
      $('sw-airplane').classList.toggle('on', on); // réponse visible tout de suite, la vue suivante fait foi
      send({ a: 'airplane', on: on });
      // Geste ignoré par le serveur (trop rapproché) : l'interrupteur revient à ce que dit la dernière vue.
      setTimeout(function () { if (state.view) { paintStatic(state.view); } }, PENDING_MS);
      return;
    }
    if (t.closest('#row-faceid')) {
      if (!state.view.owner) {
        notOwner('Seul le propriétaire peut régler Face ID');
      } else if (state.view.faceId) {
        $('sw-faceid').classList.remove('on'); // réponse visible tout de suite, la vue suivante fait foi
        send({ a: 'faceId', on: false });
        setTimeout(function () { if (state.view) { paintStatic(state.view); } }, PENDING_MS);
      } else {
        openSheet('faceid'); // le code, puis {"a":"faceId","on":true,"code":…}
      }
      return;
    }
    if (t.closest('#row-code')) {
      if (state.view.owner) {
        openSheet('change');
      } else {
        notOwner('Seul le propriétaire peut modifier le code');
      }
      return;
    }
    if (t.closest('#row-erase')) {
      if (state.view.owner) {
        openSheet('erase');
      } else {
        notOwner('Seul le propriétaire peut effacer le téléphone');
      }
      return;
    }
    if (t.closest('#row-lock')) {
      startPending('lock');
      send({ a: 'lock' });
    }
  }

  /** Les touchers de la feuille « Carte SIM » : chacun envoie un geste, ou ferme, ou déplie la liste des demandes. */
  function simTap(t) {
    if (t.closest('#sim-close')) {
      closeSim();
      return;
    }
    if (!state.view) {
      return;
    }
    var choice = t.closest('[data-slot]');
    if (choice) {
      var slot = Number(choice.getAttribute('data-slot'));
      if (integer(slot, 0, SLOTS - 1)) {
        simGesture({ a: 'insertSim', slot: slot });
      }
      return;
    }
    var op = t.closest('[data-op]');
    if (op) {
      var id = op.getAttribute('data-op');
      if (OPERATOR_ID.test(id)) {
        simGesture({ a: 'requestSim', op: id });
      }
      return;
    }
    if (t.closest('#sim-pay')) {
      simGesture({ a: 'payPlan' });
      return;
    }
    if (t.closest('#sim-remove')) {
      simGesture({ a: 'removeSim' });
      return;
    }
    if (t.closest('#sim-request')) {
      if ($('sim-request').classList.contains('disabled')) {
        return;
      }
      state.requestsOpen = !state.requestsOpen;
      paintRequests(state.view.net);
      scheduleLayout(150);
    }
  }

  /** Les boutons de l'assistant ; vrai si le toucher lui revenait. */
  function wizardTap(t) {
    var step = wizardStep();
    if (step === null) {
      return false;
    }
    if (step === 'ready') {
      if (t.closest('#wz-done-start')) {
        setScreen('home');
      }
      return true;
    }
    if (step === 'code') {
      if (t.closest('#setup-back')) {
        goWizard('wallpaper');
        return true;
      }
      return false; // le clavier
    }
    if (t.closest('#wz-start')) {
      goWizard('quick');
    } else if (t.closest('#wz-quick-back')) {
      goWizard('hello');
    } else if (t.closest('#wz-quick-next')) {
      goWizard('wallpaper');
    } else if (t.closest('#wz-wp-back')) {
      goWizard('quick');
    } else if (t.closest('#wz-wp-next')) {
      goWizard('code');
    } else {
      var thumb = t.closest('.wz-thumb');
      if (thumb) {
        chooseWallpaper(thumb.getAttribute('data-wp'));
      }
    }
    return true;
  }

  function flash(key) {
    key.classList.add('down');
    setTimeout(function () { key.classList.remove('down'); }, 120);
  }

  // Dans MCEF, la touche arrive sans `key` lisible (le code de balayage n'a pas la forme que Chromium attend sous
  // Windows) : on se rabat sur keyCode (chiffres du haut, pavé numérique, Retour arrière).
  function keyOf(e) {
    if (/^[0-9]$/.test(e.key)) {
      return e.key;
    }
    if (e.key === 'Backspace') {
      return 'back';
    }
    var c = e.keyCode || e.which || 0;
    if (c >= 48 && c <= 57) {
      return String(c - 48);
    }
    if (c >= 96 && c <= 105) {
      return String(c - 96);
    }
    return c === 8 ? 'back' : null;
  }

  function onKey(e) {
    if (antennaKey(e) || telKey(e) || msgKey(e) || echoKey(e) || shadowKey(e) || miKey(e)) {
      return;
    }
    var k = keyOf(e);
    if (k === null || !activeEntry()) {
      return;
    }
    e.preventDefault();
    var el = $(k === 'back' ? 'key-back' : 'key-' + k);
    if (el) {
      flash(el);
    }
    press(k);
  }

  // Retours d'essai du 27/11 : une touche traduite par le jeu (PhoneKeys.press), passée aux mêmes règles qu'une
  // touche du navigateur. Rien d'autre que "0" à "9", "back" et "enter" n'est accepté.
  function gameKey(k, repeat) {
    if (typeof k !== 'string' || !/^(?:[0-9]|back|enter)$/.test(k)) {
      return;
    }
    onKey({
      key: k === 'back' ? 'Backspace' : (k === 'enter' ? 'Enter' : k),
      keyCode: 0,
      which: 0,
      repeat: repeat === true,
      preventDefault: function () {}
    });
  }

  function editable(el) {
    return !!el && (el.tagName === 'INPUT' || el.tagName === 'TEXTAREA' || el.isContentEditable === true);
  }

  // Le jeu laisse sa saisie à un champ qui a la main et y tape lui-même les chiffres du pavé (et, dans un champ de
  // chiffres, ceux de la rangée du haut) : il apprend ici quel genre de champ a la main (au départ, aucun).
  var textFocusSent = 'none';

  function fieldKind(el) {
    if (!editable(el)) {
      return 'none';
    }
    var mode = (el.getAttribute('inputmode') || '').toLowerCase();
    return mode === 'numeric' || mode === 'decimal' || el.type === 'tel' || el.type === 'number' ? 'digits' : 'text';
  }

  function reportTextFocus() {
    var kind = fieldKind(document.activeElement);
    if (kind !== textFocusSent) {
      textFocusSent = kind;
      send({ a: 'textFocus', field: kind });
    }
  }

  function onScroll() {
    $('nav').classList.toggle('solid', $('settings-scroll').scrollTop > 36);
    scheduleLayout(150);
  }

  // ------------------------------------------------------------------------------------------- Application Mairie (lot Maire M4)

  // Le jeu écrit tout l'écran (window.phone.town) ; la page le dessine et ne renvoie que des rangs et ce qui est tapé.
  var tw = {
    view: null, // le dernier écran reçu
    serial: 0 // le formulaire dont les champs sont posés
  };

  function twList(list) {
    return Array.isArray(list) ? list : [];
  }

  function twButton(id, act, cls) {
    var b = el('span', 'tw-btn' + (cls || '') + (act.danger ? ' danger' : '') + (act.active === false ? ' off' : ''),
      String(act.label));
    b.id = id;
    return b;
  }

  function twActs(box, acts) {
    twList(acts).forEach(function (act) {
      if (act && finite(act.k)) {
        box.appendChild(twButton('tw-act-' + act.k, act));
      }
    });
  }

  function paintTown() {
    var v = tw.view || {};
    var form = v.form && typeof v.form === 'object' ? v.form : null;
    var ask = v.confirm && typeof v.confirm === 'object' ? v.confirm : null;
    miClass('town', 'form', !!form && !ask);
    miClass('town', 'confirm', !!ask);
    var tabs = $('tw-tabs');
    clearBox(tabs);
    twList(v.tabs).forEach(function (t) {
      var tab = el('span', t.on ? 'tw-tab on' : 'tw-tab', String(t.label));
      tab.id = 'tw-tab-' + String(t.id).toLowerCase(); // les boîtes relevées n’admettent que les minuscules
      tabs.appendChild(tab);
    });
    var head = $('tw-head');
    clearBox(head);
    twList(v.head).forEach(function (line) { head.appendChild(el('div', '', String(line))); });
    setText('tw-status', v.status ? String(v.status) : '');
    $('tw-status').classList.toggle('bad', v.bad === true);
    setText('tw-message', tw.view ? String(v.message || '') : 'Chargement…');
    var list = $('tw-list');
    clearBox(list);
    twList(v.items).forEach(function (item) {
      var row = el('div', 'tw-item');
      if (item.title) {
        row.appendChild(el('div', 'tw-name', String(item.title)));
      }
      row.appendChild(el('div', 'tw-detail', String(item.detail || '')));
      var acts = el('div', 'tw-acts');
      twActs(acts, item.acts);
      row.appendChild(acts);
      list.appendChild(row);
    });
    var foot = $('tw-foot');
    clearBox(foot);
    twActs(foot, v.foot);
    paintTownForm(form);
    var lines = $('tw-ask-lines');
    clearBox(lines);
    setText('tw-ask-title', ask ? String(ask.title) : '');
    setText('tw-ok', ask ? String(ask.ok) : '');
    setText('tw-no', ask ? String(ask.cancel) : '');
    $('tw-ok').classList.toggle('danger', !!ask && ask.danger === true);
    if (ask) {
      twList(ask.lines).forEach(function (line) { lines.appendChild(el('div', 'tw-line', String(line))); });
    }
    scheduleLayout(150);
  }

  /** Les champs ne sont reposés que pour un nouveau formulaire : ce qui est tapé survit aux nouveaux écrans. */
  function paintTownForm(form) {
    var box = $('tw-fields');
    setText('tw-form-title', form ? String(form.title) : '');
    setText('tw-submit', form ? String(form.submit) : '');
    setText('tw-error', form ? String(form.error || '') : '');
    if (!form) {
      clearBox(box);
      tw.serial = 0;
      return;
    }
    if (tw.serial === form.serial) {
      return;
    }
    tw.serial = form.serial;
    clearBox(box);
    $('mi-town').querySelector('.mi-body').scrollTop = 0;
    twList(form.fields).forEach(function (field) {
      box.appendChild(el('div', 'tw-label', String(field.label)));
      var input = el(field.kind === 'area' ? 'textarea' : 'input', field.kind === 'area' ? 'ad-field ad-area' : 'ad-field');
      input.id = 'tw-f-' + field.id;
      input.setAttribute('data-field', field.id);
      input.maxLength = num(field.max, 1, 1000, 100);
      if (field.kind !== 'area') {
        input.type = 'text';
        input.setAttribute('autocomplete', 'off');
      }
      input.setAttribute('spellcheck', 'false');
      box.appendChild(input);
    });
  }

  function twSubmit() {
    var message = { a: 'townSubmit' };
    var fields = $('tw-fields').querySelectorAll('[data-field]');
    for (var i = 0; i < fields.length; i++) {
      message[fields[i].getAttribute('data-field')] = fields[i].value;
    }
    send(message);
  }

  /** Java appelle window.phone.town(écran). */
  function onTown(raw) {
    if (!raw || typeof raw !== 'object' || mi.open !== 'town') {
      return;
    }
    tw.view = raw;
    paintTown();
  }

  miPages.town = {
    enter: function () {
      tw.view = null;
      $('mi-town').querySelector('.mi-body').scrollTop = 0;
      paintTown();
      send({ a: 'townOpen' });
    },
    leave: function () {
      send({ a: 'townLeave' });
    },
    forget: function () {
      tw.view = null;
      tw.serial = 0;
      clearBox($('tw-fields'));
    },
    reach: function () {
      send({ a: 'townAsk' });
    },
    rects: function (add) {
      var form = $('mi-town').classList.contains('is-form');
      var ask = $('mi-town').classList.contains('is-confirm');
      var clip = miClip('town');
      if (!form && !ask) {
        add('tw-close');
      }
      if (form) {
        add('tw-cancel');
        add('tw-submit', clip);
      } else if (ask) {
        add('tw-ok', clip);
        add('tw-no', clip);
      }
      var zones = $('mi-town').querySelectorAll('[id^="tw-tab-"], [id^="tw-act-"], [id^="tw-f-"]');
      for (var i = 0; i < zones.length; i++) {
        add(zones[i].id, clip);
      }
    },
    tap: function (t) {
      var b;
      if (t.closest('#tw-close')) {
        closeMini();
      } else if (t.closest('#tw-cancel') || t.closest('#tw-no')) {
        send({ a: 'townCancel' });
      } else if (t.closest('#tw-submit')) {
        twSubmit();
      } else if (t.closest('#tw-ok')) {
        send({ a: 'townConfirm' });
      } else if ((b = t.closest('[id^="tw-tab-"]'))) {
        send({ a: 'townTab', tab: b.id.slice(7).toUpperCase() });
        $('mi-town').querySelector('.mi-body').scrollTop = 0;
      } else if ((b = t.closest('[id^="tw-act-"]'))) {
        if (!b.classList.contains('off')) {
          send({ a: 'townAct', k: Number(b.id.slice(7)) });
        }
      }
    },
    /** Entrée dans un texte à plusieurs lignes passe à la ligne, comme aux Annonces. */
    key: function (e) {
      var input = document.activeElement;
      if (!input || input.tagName !== 'TEXTAREA' || !$('tw-fields').contains(input)
        || phoneEl.classList.contains('alert-open') || call.shown || !(e.key === 'Enter' || (e.keyCode || e.which) === 13)) {
        return false;
      }
      e.preventDefault();
      if (input.value.length < input.maxLength) {
        input.setRangeText('\n', input.selectionStart, input.selectionEnd, 'end');
      }
      return true;
    },
    state: function () {}
  };

  // ------------------------------------------------------------------------------------------- Faux serveur (#mock)

  function startMock() {
    // Un téléphone neuf : l'assistant de première configuration. phoneMock.locked() passe au téléphone déjà codé.
    var mock = {
      photoCount: 7,
      code: null,
      session: 1,
      lock: 'SETUP',
      battery: 76,
      wallpaper: 'aube',
      airplane: false,
      owner: true,
      ownerName: 'Alex',
      failures: 0,
      lockedUntil: 0,
      maxAttempts: 5,
      lockoutMillis: 60000,
      // Lot T2 : la carte logée, deux cartes dans l'inventaire, deux opérateurs (dont un nom de 24 caractères).
      lodged: { number: '06 12 34 56 78', holder: 'Alex', op: 'a1b2c3d4e5f6', validity: 'ACTIVE' },
      inventory: [
        { slot: 3, number: '07 41 85 29 63', holder: '', op: '3f2a9c1b0d4e', validity: 'ACTIVE' },
        { slot: 12, number: '06 55 44 33 22', holder: 'Alex', op: 'a1b2c3d4e5f6', validity: 'UNKNOWN' },
        // Lot T6 : une carte impayée et une suspendue, chez la Coopérative (tarif qui change demain).
        { slot: 17, number: '07 20 30 40 50', holder: 'Alex', op: '3f2a9c1b0d4e', validity: 'ACTIVE', unpaid: 14 },
        { slot: 18, number: '07 60 70 80 90', holder: 'Alex', op: '3f2a9c1b0d4e', validity: 'SUSPENDED', unpaid: 7 }
      ],
      operators: [
        { id: 'a1b2c3d4e5f6', name: 'Mairie', bars: 4, tariff: 7, nextTariff: null },
        { id: '3f2a9c1b0d4e', name: 'Coopérative du Lagon Sud', bars: 2, tariff: 7, nextTariff: 10 }
      ],
      requested: {},
      requestsFull: false,
      founder: true,
      founderOp: 'a1b2c3d4e5f6', // l'opérateur fondé : la Mairie
      faceId: false, // Face ID (retours d'essai du 27/11)
      // « Partager mon numéro » : trois personnes à proximité (dont un nom de 22 caractères), les demandes posées.
      nearby: [{ id: 101, name: 'Maëlys' }, { id: 102, name: 'Capitaine_Barbe_Grise' }, { id: 103, name: 'Noé' }],
      shared: {},
      lastShare: 0
    };

    function operatorOf(id) {
      for (var i = 0; i < mock.operators.length; i++) {
        if (mock.operators[i].id === id) {
          return mock.operators[i];
        }
      }
      return null;
    }

    /**
     * OperatorPanels.canOpenFromPhone : le fondateur, son téléphone déverrouillé, hors mode avion, une carte active de son
     * opérateur, une barre. La même réponse grise l'icône et refuse le toucher.
     */
    function appOpens() {
      var c = mock.lodged;
      var own = c && c.validity === 'ACTIVE' && c.op === mock.founderOp ? operatorOf(c.op) : null;
      return mock.lock === 'UNLOCKED' && mock.owner && mock.founder && !mock.airplane && !!own && own.bars > 0;
    }

    /** PhoneService.plan : le régime avec le fondateur du moment ; nul sans ligne ou pour un autre que le propriétaire. */
    function mockPlan(card, op) {
      if (!card || !op || !mock.owner) {
        return null;
      }
      var regime = !card.holder ? 'PREPAID'
        : mock.founder && card.op === mock.founderOp && card.holder === mock.ownerName ? 'FOUNDER' : 'BILLED';
      var tariff = op.tariff || 0;
      var next = typeof op.nextTariff === 'number' ? op.nextTariff : null;
      var unpaid = card.unpaid || 0;
      return { regime: regime, tariff: tariff, tariffText: mockCoins(tariff), nextTariff: next,
        nextTariffText: next === null ? null : mockCoins(next), unpaid: unpaid, unpaidText: mockCoins(unpaid),
        suspended: card.validity === 'SUSPENDED' };
    }

    /** Ce que le serveur calcule (PhoneService.netView) : le faux serveur en suit les règles, la page n'en a aucune. */
    function netView(unlocked) {
      var c = mock.lodged;
      var line = c && (c.validity === 'ACTIVE' || c.validity === 'SUSPENDED') ? c : null;
      var op = line ? operatorOf(line.op) : null;
      var bars = line && op && line.validity === 'ACTIVE' && !mock.airplane ? op.bars : 0;
      var sim = c ? c.validity : 'NONE';
      if (!unlocked) {
        // PhoneNetView.locked() : l'état grossier, l'opérateur, les barres.
        return { sim: sim === 'NONE' || sim === 'UNKNOWN' ? sim : 'ACTIVE', operator: op ? op.name : '', bars: bars,
          founderApp: false, founderAppAvailable: false, choices: [], requestable: [] };
      }
      var choices = [];
      for (var i = 0; i < mock.inventory.length; i++) {
        var k = mock.inventory[i];
        var ko = operatorOf(k.op);
        choices.push({ slot: k.slot, number: k.number, operator: ko ? ko.name : '', validity: k.validity });
      }
      var requestable = [];
      if (!mock.airplane && sim !== 'ACTIVE' && mock.owner) {
        for (var j = 0; j < mock.operators.length; j++) {
          requestable.push({ id: mock.operators[j].id, name: mock.operators[j].name, bars: mock.operators[j].bars });
        }
      }
      return {
        sim: sim, operator: op ? op.name : '', bars: bars, number: line ? line.number : '',
        holder: line ? line.holder : '', founderApp: mock.owner && mock.founder,
        founderAppAvailable: appOpens(), choices: mock.owner ? choices : [], requestable: requestable,
        plan: mockPlan(line, op)
      };
    }

    function view(last) {
      var now = Date.now();
      var remaining = Math.max(0, mock.lockedUntil - now);
      var lockout = remaining > 0 ? Math.ceil(remaining / 1000) : 0;
      var unlocked = mock.lock === 'UNLOCKED';
      return {
        session: mock.session, lock: mock.lock, battery: mock.battery, serverMillis: now, zoneOffsetSeconds: 3600,
        wallpaper: mock.wallpaper, airplane: unlocked && mock.airplane, owner: unlocked && mock.owner,
        faceId: unlocked && mock.owner && mock.faceId,
        ownerName: unlocked ? mock.ownerName : '', attemptsLeft: lockout > 0 ? 0 : mock.maxAttempts - mock.failures,
        lockoutSeconds: lockout, last: last || 'NONE', net: netView(unlocked)
      };
    }

    function mockSimGesture(m) {
      var i;
      if (mock.lock !== 'UNLOCKED') {
        return null;
      }
      if (!mock.owner) {
        return 'NOT_OWNER';
      }
      if (m.a === 'insertSim') {
        for (i = 0; i < mock.inventory.length; i++) {
          var k = mock.inventory[i];
          if (k.slot === m.slot) {
            if (k.validity === 'UNKNOWN') {
              return 'SIM_UNKNOWN';
            }
            var before = mock.lodged;
            mock.inventory.splice(i, 1);
            if (before) {
              before.slot = m.slot;
              mock.inventory.splice(i, 0, before);
            }
            mock.lodged = k;
            return 'SIM_INSERTED';
          }
        }
        return 'SIM_UNKNOWN';
      }
      if (m.a === 'removeSim') {
        if (!mock.lodged) {
          return 'NONE';
        }
        var free = 0;
        for (i = 0; i < mock.inventory.length; i++) {
          free = Math.max(free, mock.inventory[i].slot + 1);
        }
        mock.lodged.slot = free;
        mock.inventory.push(mock.lodged);
        mock.lodged = null;
        return 'SIM_REMOVED';
      }
      if (m.a === 'payPlan') {
        return 'PLAN_PAID';
      }
      if (m.a === 'requestSim') {
        if (mock.airplane || !operatorOf(m.op)) {
          return 'NO_NETWORK';
        }
        if (mock.requested[m.op]) {
          return 'ALREADY_REQUESTED';
        }
        if (mock.requestsFull) {
          return 'REQUESTS_FULL';
        }
        mock.requested[m.op] = true;
        return 'SIM_REQUESTED';
      }
      // antennaApp (PhoneService.openOperatorApp) : la même condition que l'icône grisée.
      if (!appOpens()) {
        return 'NO_NETWORK';
      }
      openOperator();
      return 'NONE';
    }

    // Appli « Antenne » : un faux opérateur au nom de 24 caractères, 32 antennes, 70 cartes (trois pages), quatre
    // demandes, cinq opérateurs au relais. Le faux serveur applique les gestes comme OperatorActions (droits, plafond,
    // état des cartes) ; la page n'en sait rien.
    var op = {
      session: 0,
      open: false,
      name: 'Compagnie des Eaux Vives',
      rights: { cards: true, tariff: true },
      tariff: 12,
      nextTariff: null,
      cap: 40,
      page: 0,
      antennas: [],
      cards: [],
      requests: [],
      relay: [],
      tax: 20,
      timer: null
    };

    function hex(n, w) {
      var s = n.toString(16);
      while (s.length < w) { s = '0' + s; }
      return s;
    }

    function uuid(kind, i) {
      return hex(kind, 8) + '-0000-4000-8000-' + hex(i, 12);
    }

    function fillOperator(short) {
      var i;
      op.antennas = [];
      op.cards = [];
      op.requests = [];
      op.relay = [];
      var n = short ? 1 : 32;
      for (i = 0; i < n; i++) {
        op.antennas.push({ id: uuid(1, i), dimension: i % 7 === 3 ? 'minecraft:the_nether' : 'minecraft:overworld',
          x: -2400 + i * 137, y: 64 + (i % 5), z: 1800 - i * 91,
          state: short ? 'RUNNING' : ['RUNNING', 'RUNNING', 'NO_POWER', 'STOPPED', 'FAULT'][i % 5],
          standby: 40, clients: 6 * (i % 4), traffic: 9 * (i % 3), feToday: 12345 * (i + 1), feYesterday: 98765 + i,
          main: i === 0, overReceive: !short && i % 6 === 1 });
      }
      if (!short) {
        var holders = ['Alex', '', 'Noa', 'Capitaine Barbe-Grise', 'Lila', 'Tom'];
        for (i = 0; i < 70; i++) {
          op.cards.push({ id: uuid(2, i), number: '06 ' + two(10 + i % 90) + ' ' + two((i * 7) % 100) + ' '
            + two((i * 13) % 100) + ' ' + two((i * 29) % 100), holder: holders[i % holders.length],
            state: i % 9 === 4 ? 'SUSPENDED' : i % 11 === 7 ? 'DEACTIVATED' : 'ACTIVE',
            unpaid: holders[i % holders.length] && (i % 9 === 4 || i % 6 === 2) ? 14 : 0 });
        }
        var names = ['Maëlys', 'Quentin_Bricoleur', 'Sam', 'Abcdefghijklmnop'];
        for (i = 0; i < names.length; i++) {
          op.requests.push({ id: uuid(3, i), name: names[i], at: Date.now() - (i + 1) * 3600000 });
        }
        op.relay = [{ name: op.name, antennas: 32, inService: 18 }, { name: 'Mairie', antennas: 3, inService: 3 },
          { name: 'Coopérative du Lagon Sud', antennas: 2, inService: 0 }, { name: 'Radio Île', antennas: 0,
            inService: 0 }, { name: 'Les Naufragés', antennas: 5, inService: 1 }];
      } else {
        op.relay = [{ name: op.name, antennas: 1, inService: 1 }];
      }
    }
    fillOperator(false);

    /** Une ligne de carte comme OperatorViews la remplit (lot T6 : régime et impayé). */
    function mockCardLine(c) {
      var unpaid = c.unpaid || 0;
      return { id: c.id, number: c.number, holder: c.holder, state: c.state,
        regime: !c.holder ? 'PREPAID' : c.holder === mock.ownerName ? 'FOUNDER' : 'BILLED',
        unpaid: unpaid, unpaidText: mockCoins(unpaid) };
    }

    function opView() {
      var pages = Math.max(1, Math.ceil(op.cards.length / 32));
      op.page = Math.min(op.page, pages - 1);
      var antennas = [];
      for (var i = 0; i < op.antennas.length; i++) {
        var a = op.antennas[i];
        var total = a.standby + a.clients + a.traffic;
        antennas.push({ id: a.id, dimension: a.dimension, x: a.x, y: a.y, z: a.z, state: a.state,
          standby: a.standby, clients: a.clients, traffic: a.traffic, total: total, feToday: a.feToday,
          feYesterday: a.feYesterday, main: a.main, overReceive: a.overReceive });
      }
      var relay = [];
      for (var r = 0; r < op.relay.length; r++) {
        var s = op.relay[r];
        relay.push({ name: s.name, antennas: s.antennas, inService: s.inService,
          status: s.inService > 0 ? 'joignable' : s.antennas > 0 ? 'hors tension' : 'sans antenne' });
      }
      var due = 0;
      for (var u = 0; u < op.cards.length; u++) {
        due += op.cards[u].unpaid || 0;
      }
      return { session: op.session, name: op.name, rights: { cards: op.rights.cards, tariff: op.rights.tariff },
        tariff: op.tariff, tariffText: mockCoins(op.tariff), nextTariff: op.nextTariff,
        nextTariffText: op.nextTariff === null ? null : mockCoins(op.nextTariff), cap: op.cap, capText: mockCoins(op.cap),
        antennas: antennas,
        cards: { page: op.page, pages: pages, total: op.cards.length,
          items: op.cards.slice(op.page * 32, op.page * 32 + 32).map(mockCardLine) }, requests: op.requests.slice(),
        relay: relay, unpaidTotal: due, unpaidTotalText: mockCoins(due), taxPercent: op.tax };
    }

    /** Comme CoinMath.format, avec les valeurs par défaut (10 pièces font la coupure suivante) : faux serveur seulement. */
    function mockCoins(n) {
      var names = [['cuivre', 'cuivres'], ['argent', 'argent'], ['or', 'or'], ['émeraude', 'émeraudes'], ['rubis', 'rubis']];
      if (n <= 0) { return '0 cuivre'; }
      var parts = [];
      for (var i = 4; i >= 0; i--) {
        var unit = Math.pow(10, i);
        var k = i === 4 ? Math.floor(n / unit) : Math.floor(n / unit) % 10;
        if (k > 0) { parts.push(k + ' ' + names[i][k > 1 ? 1 : 0]); }
      }
      return parts.join(' ');
    }

    function pushOp(message) {
      setTimeout(function () {
        if (!op.open) { return; }
        window.phone.antenna(opView());
        if (message) { window.phone.antennaStatus(message); }
      }, 180);
    }

    function cardById(id) {
      for (var i = 0; i < op.cards.length; i++) {
        if (op.cards[i].id === id) { return op.cards[i]; }
      }
      return null;
    }

    function openOperator() {
      op.session++;
      op.open = true;
      op.page = 0;
      clearInterval(op.timer);
      // Comme le serveur, une vue toutes les 20 tics : la consommation du jour avance.
      op.timer = setInterval(function () {
        for (var i = 0; i < op.antennas.length; i++) {
          var a = op.antennas[i];
          if (a.state === 'RUNNING') { a.feToday += (a.standby + a.clients + a.traffic) * 20; }
        }
        pushOp(null);
      }, 1000);
      pushOp(null);
    }

    function opGesture(m) {
      if (!op.open) { return; }
      var c;
      var i;
      switch (m.a) {
        case 'opClose':
          op.open = false;
          clearInterval(op.timer);
          return;
        case 'opTariff':
          if (!op.rights.tariff) { pushOp("Vous n'avez pas ce droit."); return; }
          if (m.value > op.cap) { pushOp('Au-dessus du plafond : ' + mockCoins(op.cap) + ' au plus.'); return; }
          op.nextTariff = m.value;
          pushOp('Tarif de demain : ' + mockCoins(m.value) + '.');
          return;
        case 'opIssue':
        case 'opRefuse':
          for (i = 0; i < op.requests.length; i++) {
            if (op.requests[i].id === m.id) {
              var who = op.requests.splice(i, 1)[0];
              if (m.a === 'opIssue') {
                op.cards.unshift({ id: uuid(4, op.cards.length), number: '07 11 22 33 ' + two(op.cards.length % 100),
                  holder: who.name, state: 'ACTIVE' });
                pushOp('Carte émise pour ' + who.name + ' : elle est dans votre inventaire.');
              } else {
                pushOp('Demande de ' + who.name + ' refusée.');
              }
              return;
            }
          }
          return;
        case 'opAnonymous':
          op.cards.unshift({ id: uuid(5, op.cards.length), number: '06 99 88 77 ' + two(op.cards.length % 100),
            holder: '', state: 'ACTIVE' });
          pushOp('SIM sans nom émise : elle est dans votre inventaire.');
          return;
        case 'opSuspend':
          c = cardById(m.id);
          if (c && c.state === 'ACTIVE') { c.state = 'SUSPENDED'; pushOp('Carte ' + c.number + ' suspendue.'); }
          return;
        case 'opReactivate':
          c = cardById(m.id);
          if (c && c.state === 'SUSPENDED') { c.state = 'ACTIVE'; pushOp('Carte ' + c.number + ' réactivée.'); }
          return;
        case 'opReplace':
          c = cardById(m.id);
          if (c && c.state !== 'DEACTIVATED') {
            pushOp('Carte ' + c.number + " remplacée : la nouvelle est dans votre inventaire, l'ancienne ne vaut plus rien.");
          }
          return;
        case 'opDeactivate':
          c = cardById(m.id);
          if (c && c.state !== 'DEACTIVATED') {
            c.state = 'DEACTIVATED';
            pushOp('Carte ' + c.number + ' désactivée pour toujours : sa place est libérée.');
          }
          return;
        case 'opMain':
          for (i = 0; i < op.antennas.length; i++) { op.antennas[i].main = op.antennas[i].id === m.id; }
          pushOp('Antenne principale désignée.');
          return;
        case 'opPage':
          op.page = m.n;
          pushOp(null);
          return;
        default:
          return;
      }
    }

    function check(code) {
      var now = Date.now();
      if (now < mock.lockedUntil) {
        return 'LOCKED_OUT';
      }
      if (code === mock.code) {
        mock.failures = 0;
        return 'NONE';
      }
      mock.failures++;
      if (mock.failures >= mock.maxAttempts) {
        mock.failures = 0;
        mock.lockedUntil = now + mock.lockoutMillis;
        return 'LOCKED_OUT';
      }
      return 'WRONG_CODE';
    }

    function valid(code) { return typeof code === 'string' && /^[0-9]{4}$/.test(code); }

    function reply(last) {
      setTimeout(function () { render(view(last)); }, 220);
    }

    /** ShareService : la liste, et l'envoi (une demande par personne, une toutes les 3 s, carte active exigée). */
    function shareGesture(m) {
      var message = '';
      var active = !!mock.lodged && mock.lodged.validity === 'ACTIVE';
      if (!active) {
        message = 'Il faut une carte SIM active pour partager son numéro.';
      } else if (m.a === 'shareSend') {
        var who = null;
        for (var i = 0; i < mock.nearby.length; i++) {
          if (mock.nearby[i].id === m.to) { who = mock.nearby[i]; }
        }
        var now = Date.now();
        if (!who) {
          message = "Ce joueur n'est plus à portée.";
        } else if (mock.shared[who.id]) {
          message = 'Une demande attend déjà la réponse de ' + who.name + '.';
        } else if (now - mock.lastShare < 3000) {
          message = 'Patientez quelques secondes avant un nouvel envoi.';
        } else {
          mock.shared[who.id] = true;
          mock.lastShare = now;
          message = 'Numéro envoyé à ' + who.name + '.';
        }
      }
      var rows = active ? mock.nearby.slice() : [];
      setTimeout(function () { window.phone.share({ rows: rows, message: message }); }, 180);
    }

    // Les photos du faux serveur : une galerie dessinée au canevas (paysages simples), la plus récente en tête.
    function mockPhotoSrc(n) {
      var c = document.createElement('canvas');
      c.width = 640;
      c.height = 360;
      var g = c.getContext('2d');
      var sky = g.createLinearGradient(0, 0, 0, 360);
      sky.addColorStop(0, ['#4a90e2', '#f6a04d', '#2b2d42', '#7bc47f'][n % 4]);
      sky.addColorStop(1, ['#bfe3ff', '#ffe0b3', '#6c6f93', '#d9f2c8'][n % 4]);
      g.fillStyle = sky;
      g.fillRect(0, 0, 640, 360);
      g.fillStyle = '#fff3a8';
      g.beginPath();
      g.arc(120 + (n * 53) % 400, 70, 34, 0, 6.3);
      g.fill();
      g.fillStyle = ['#3d7a32', '#6b4f2a', '#27472b', '#5b8c3a'][n % 4];
      g.fillRect(0, 250, 640, 110);
      g.fillStyle = '#' + ['8b5a2b', '6e6e6e', '9c6b3f', '5a5a5a'][n % 4];
      for (var k = 0; k < 4; k++) {
        g.fillRect(60 + k * 140 + (n * 17) % 40, 190 - (k + n) % 3 * 24, 54, 120 + (k + n) % 3 * 24);
      }
      g.fillStyle = 'rgba(0,0,0,0.55)';
      g.font = 'bold 40px sans-serif';
      g.fillText('#' + n, 24, 332);
      return c.toDataURL('image/jpeg', 0.6);
    }

    function mockUuid(i) {
      var h = (1000 + i).toString(16);
      return '00000000-0000-4000-8000-' + '000000000000'.slice(h.length) + h;
    }

    function mockGallery() {
      if (typeof mock.photos === 'undefined') {
        mock.photos = [];
        for (var i = 0; i < mock.photoCount; i++) {
          mock.photos.push({ id: mockUuid(i), at: Date.now() - i * 3700000, selfie: i % 4 === 3 });
        }
      }
      window.phone.photos({ kind: 'GALLERY', photos: mock.photos });
    }

    function mockImages(ids) {
      if (!Array.isArray(ids)) { return; }
      ids.slice(0, 3).forEach(function (id, k) {
        setTimeout(function () {
          for (var i = 0; i < mock.photos.length; i++) {
            if (mock.photos[i].id === id) {
              window.phone.photos({ kind: 'IMAGE', id: id, src: mockPhotoSrc(i) });
              return;
            }
          }
          window.phone.photos({ kind: 'MISSING', id: id });
        }, 80 + k * 60);
      });
    }

    function handle(m) {
      var r;
      switch (m.a) {
        case 'ready':
          reply('NONE');
          break;
        case 'setup':
          if (mock.lock !== 'SETUP') { return; }
          if (!valid(m.code)) { reply('INVALID_CODE'); return; }
          mock.code = m.code;
          if (WALLPAPERS.indexOf(m.wallpaper) >= 0) { mock.wallpaper = m.wallpaper; }
          mock.lock = 'UNLOCKED';
          reply('NONE');
          break;
        case 'unlock':
          if (mock.lock !== 'LOCKED') { return; }
          r = check(m.code);
          if (r === 'NONE') { mock.lock = 'UNLOCKED'; }
          reply(r);
          break;
        case 'lock':
          mock.lock = 'LOCKED';
          reply('NONE');
          break;
        case 'wallpaper':
          if (mock.lock === 'UNLOCKED' && WALLPAPERS.indexOf(m.id) >= 0) { mock.wallpaper = m.id; }
          reply('NONE');
          break;
        case 'airplane':
          if (mock.lock === 'UNLOCKED') { mock.airplane = m.on === true; }
          reply('NONE');
          break;
        case 'changeCode':
          if (!mock.owner) { reply('NOT_OWNER'); return; }
          if (!valid(m['new'])) { reply('INVALID_CODE'); return; }
          r = check(m.old);
          if (r === 'LOCKED_OUT') { mock.lock = 'LOCKED'; }
          if (r === 'NONE') { mock.code = m['new']; r = 'CODE_CHANGED'; }
          reply(r);
          break;
        case 'erase':
          if (!mock.owner) { reply('NOT_OWNER'); return; }
          r = check(m.code);
          if (r === 'LOCKED_OUT') { mock.lock = 'LOCKED'; }
          if (r !== 'NONE') { reply(r); return; }
          // En jeu, le serveur ferme l'écran ; ici, une nouvelle session repart du choix du code.
          mock.code = null;
          mock.session++;
          mock.lock = 'SETUP';
          mock.wallpaper = 'aube';
          mock.airplane = false;
          reply('NONE');
          break;
        case 'faceId':
          // PhoneService.faceId : déverrouillé, propriétaire ; le code pour l'activer, comme ailleurs.
          if (mock.lock !== 'UNLOCKED') { return; }
          if (!mock.owner) { reply('NOT_OWNER'); return; }
          if (m.on === true) {
            r = check(m.code);
            if (r === 'LOCKED_OUT') { mock.lock = 'LOCKED'; }
            if (r !== 'NONE') { reply(r); return; }
          }
          mock.faceId = m.on === true;
          reply(mock.faceId ? 'FACE_ID_ON' : 'FACE_ID_OFF');
          break;
        case 'shareScan':
        case 'shareSend':
          if (mock.lock !== 'UNLOCKED') { return; }
          shareGesture(m);
          break;
        case 'photoList':
          if (mock.lock === 'UNLOCKED') { setTimeout(mockGallery, 120); }
          return;
        case 'photoWant':
          if (mock.lock === 'UNLOCKED') { mockImages(m.ids); }
          return;
        case 'photoDelete':
          if (mock.lock === 'UNLOCKED') {
            mock.photos = mock.photos.filter(function (p) { return p.id !== m.id; });
            setTimeout(mockGallery, 120);
          }
          return;
        case 'cameraOpen':
          if (mock.lock === 'UNLOCKED') { window.__cameraOpened = (window.__cameraOpened || 0) + 1; }
          return;
        case 'insertSim':
        case 'removeSim':
        case 'payPlan':
        case 'requestSim':
        case 'antennaApp':
          r = mockSimGesture(m);
          if (r !== null) {
            reply(r);
          }
          break;
        case 'callDial':
        case 'callAnswer':
        case 'callDecline':
        case 'callHangup':
        case 'callMute':
        case 'callSpeaker':
        case 'contactSave':
        case 'contactRemove':
        case 'phoneApp':
          telGesture(m);
          break;
        default:
          if (typeof m.a === 'string' && m.a.indexOf('op') === 0) {
            opGesture(m);
          }
          break;
      }
    }

    // Lot T3, tâche 4b : un faux carnet (dont un nom de 32 caractères et un appel manqué), un faux réseau d'appels. Le
    // faux serveur suit CallActions (verrouillé : décrocher, refuser, raccrocher seulement) et CallUpdates (fin : NONE
    // avec le message et le carnet) ; la page n'en sait rien. 0600000000 est un numéro inconnu, 0699999999 ne répond
    // pas ; tout autre numéro décroche au bout de 2,5 s.
    var tel = {
      id: 40,
      call: null, // { id, phase, number, answeredAt, muted, speaker, timer }
      contacts: [
        { number: '0611223344', name: 'Maman' },
        { number: '0798765432', name: 'Capitaine Barbe-Grise du Lagon' },
        { number: '0655443322', name: 'Léa (forge)' },
        { number: '0712345678', name: 'Mairie de Port-Épave' },
        { number: '0687654321', name: 'Noé' }
      ],
      recents: []
    };
    (function () {
      var now = Date.now();
      var h = 3600000;
      tel.recents = [
        { number: '0611223344', kind: 'MISSED', at: now - 0.3 * h, seconds: 0 },
        { number: '0798765432', kind: 'OUTGOING', at: now - 1.2 * h, seconds: 274 },
        { number: '0645454545', kind: 'INCOMING', at: now - 3 * h, seconds: 38 },
        { number: '0655443322', kind: 'MISSED', at: now - 26 * h, seconds: 0 },
        { number: '0712345678', kind: 'OUTGOING', at: now - 50 * h, seconds: 61 },
        { number: '17', kind: 'OUTGOING', at: now - 98 * h, seconds: 12 },
        { number: '0687654321', kind: 'INCOMING', at: now - 300 * h, seconds: 3720 }
      ];
    })();

    function telName(number) {
      for (var i = 0; i < tel.contacts.length; i++) {
        if (tel.contacts[i].number === number) { return tel.contacts[i].name; }
      }
      return '';
    }

    function telBook() {
      var recents = [];
      for (var i = 0; i < tel.recents.length; i++) {
        var r = tel.recents[i];
        recents.push({ number: r.number, name: telName(r.number), kind: r.kind, at: r.at, seconds: r.seconds });
      }
      return { contacts: tel.contacts.slice(), recents: recents };
    }

    function telState(message) {
      var c = tel.call;
      if (!c) {
        return { phase: 'NONE', id: 0, number: '', name: '', seconds: 0, muted: false, speaker: false,
          message: message || '', detail: '' };
      }
      return { phase: c.phase, id: c.id, number: c.number, name: c.caller || telName(c.number),
        seconds: c.answeredAt > 0 ? Math.floor((Date.now() - c.answeredAt) / 1000) : 0, muted: c.muted,
        speaker: c.speaker, message: message || '', detail: c.detail || '' };
    }

    /** Une urgence qui sonne chez un secours : {@code window.mockSos('17')} dans la console de l'aperçu. */
    window.mockSos = function (number) {
      if (tel.call) { return; }
      tel.id++;
      tel.call = { id: 1000000000 + tel.id, phase: 'INCOMING', number: number === '15' ? '15' : '17', answeredAt: 0,
        muted: false, speaker: false, timer: null, caller: 'Bob', detail: 'Bob · 120 64 -340 · overworld' };
      telPush('', false);
    };

    function telPush(message, book) {
      var st = telState(message);
      setTimeout(function () {
        window.phone.call(st);
        if (book) { window.phone.directory(telBook()); }
      }, 160);
    }

    function telEnd(message, kind) {
      var c = tel.call;
      if (!c) { return; }
      clearTimeout(c.timer);
      tel.recents.unshift({ number: c.number, kind: kind, at: Date.now(),
        seconds: c.answeredAt > 0 ? Math.floor((Date.now() - c.answeredAt) / 1000) : 0 });
      var st = { phase: 'NONE', id: c.id, number: c.number, name: telName(c.number), seconds: 0, muted: false,
        speaker: false, message: message };
      tel.call = null;
      setTimeout(function () {
        window.phone.call(st);
        if (mock.lock === 'UNLOCKED') { window.phone.directory(telBook()); }
      }, 160);
    }

    function telIncoming(number) {
      if (tel.call) { return; }
      tel.id++;
      tel.call = { id: tel.id, phase: 'INCOMING', number: number || '0611223344', answeredAt: 0, muted: false,
        speaker: false, timer: null };
      telPush('', false);
    }

    function telGesture(m) {
      var unlocked = mock.lock === 'UNLOCKED';
      var c = tel.call;
      switch (m.a) {
        case 'callDial':
          // Le 17 et le 15 passent écran verrouillé (bouton « Urgence »), comme chez CallActions.
          var sos = m.number === '17' || m.number === '15';
          if (!unlocked && !sos) { return; }
          if (c) { telPush(sos ? "Raccrochez d'abord" : 'Un appel est déjà en cours', false); return; }
          if (mock.airplane) { telPush('Mode avion', false); return; }
          if (m.number === '0600000000') { telPush('Numéro inconnu', false); return; }
          tel.id++;
          tel.call = { id: tel.id, phase: 'OUTGOING', number: m.number, answeredAt: 0, muted: false, speaker: false,
            timer: null };
          tel.call.timer = setTimeout(function () {
            if (!tel.call || tel.call.phase !== 'OUTGOING') { return; }
            if (tel.call.number === '0699999999') { telEnd('Pas de réponse', 'OUTGOING'); return; }
            tel.call.phase = 'ACTIVE';
            tel.call.answeredAt = Date.now();
            telPush('', false);
          }, tel.call.number === '0699999999' ? 4000 : 2500);
          telPush('', false);
          return;
        case 'callAnswer':
          if (c && c.phase === 'INCOMING') { c.phase = 'ACTIVE'; c.answeredAt = Date.now(); telPush('', false); }
          return;
        case 'callDecline':
          if (c && c.phase === 'INCOMING') { telEnd('Appel refusé', 'MISSED'); }
          return;
        case 'callHangup':
          if (c && c.phase !== 'INCOMING') { telEnd('Appel terminé', 'OUTGOING'); }
          return;
        case 'callMute':
        case 'callSpeaker':
          if (!unlocked || !c) { return; }
          if (m.a === 'callMute') { c.muted = m.on === true; } else { c.speaker = m.on === true; }
          telPush('', false);
          return;
        case 'contactSave':
          if (!unlocked) { return; }
          if (!/^0[67][0-9]{8}$/.test(m.number)) { telPush('Numéro invalide', true); return; }
          var name = String(m.name).replace(/\s+/g, ' ').trim();
          if (!name || name.length > 32) { telPush('Nom invalide', true); return; }
          for (var i = 0; i < tel.contacts.length; i++) {
            if (tel.contacts[i].number === m.number) { tel.contacts[i].name = name; telPush('', true); return; }
          }
          if (tel.contacts.length >= 100) { telPush('Carnet plein', true); return; }
          tel.contacts.push({ number: m.number, name: name });
          tel.contacts.sort(function (a, b) { return a.name.localeCompare(b.name, 'fr'); });
          telPush('', true);
          return;
        case 'contactRemove':
          if (!unlocked) { return; }
          tel.contacts = tel.contacts.filter(function (k) { return k.number !== m.number; });
          telPush('', true);
          return;
        case 'phoneApp':
          if (unlocked) { telPush('', true); }
          return;
        default:
          return;
      }
    }
    tel.contacts.sort(function (a, b) { return a.name.localeCompare(b.name, 'fr'); });

    window.oneforall.mock = handle;
    // Commandes de la console, pour l'essai : phoneMock.setup(), phoneMock.locked(), phoneMock.notOwner(),
    // phoneMock.battery(12) ; lot T2 : phoneMock.bars(2) (barres de l'opérateur de la carte logée),
    // phoneMock.sim('UNKNOWN' | 'SUSPENDED' | 'DEACTIVATED' | 'ACTIVE' | 'NONE'), phoneMock.full(true) (file de demandes
    // pleine), phoneMock.founder(false), phoneMock.airplane(true), phoneMock.many() (41 cartes, 16 opérateurs) ;
    // tâche 10 : phoneMock.antennaShort(), antennaLong(), antennaRights(cartes, tarif), antennaPower(false),
    // antennaClosedByServer() ; lot T6 : antennaCards(impayés) (cinq cartes, un cas de chaque régime et état).
    // L'icône « Antenne » est vive au départ ; airplane(true), bars(0),
    // sim('SUSPENDED' | 'NONE') la grisent ; founder(false) la retire.
    window.phoneMock = {
      state: mock,
      bars: function (n) {
        var op = mock.lodged ? operatorOf(mock.lodged.op) : null;
        if (op) { op.bars = n; }
        render(view('NONE'));
      },
      sim: function (validity) {
        if (validity === 'NONE') {
          mock.lodged = null;
        } else {
          if (!mock.lodged) {
            mock.lodged = { number: '06 12 34 56 78', holder: 'Alex', op: 'a1b2c3d4e5f6', validity: 'ACTIVE' };
          }
          mock.lodged.validity = validity;
        }
        render(view('NONE'));
      },
      full: function (on) { mock.requestsFull = on !== false; render(view('NONE')); },
      founder: function (on) { mock.founder = on !== false; render(view('NONE')); },
      airplane: function (on) { mock.airplane = on !== false; render(view('NONE')); },
      many: function () {
        mock.inventory = [];
        for (var s = 0; s < 41; s++) {
          mock.inventory.push({ slot: s, number: '07 00 00 ' + (s < 10 ? '0' : '') + s + ' 00', holder: '',
            op: s % 2 ? '3f2a9c1b0d4e' : 'a1b2c3d4e5f6', validity: s % 3 ? 'ACTIVE' : 'SUSPENDED' });
        }
        mock.operators = mock.operators.slice(0, 2);
        for (var o = 2; o < 16; o++) {
          var hex = o.toString(16);
          mock.operators.push({ id: '00000000000' + hex, name: 'Opérateur numéro ' + o, bars: o % 5 });
        }
        render(view('NONE'));
      },
      setup: function () {
        mock.session++; mock.code = null; mock.lock = 'SETUP'; mock.wallpaper = 'aube'; render(view('NONE'));
      },
      locked: function () { mock.session++; mock.code = '1234'; mock.lock = 'LOCKED'; render(view('NONE')); },
      notOwner: function () { mock.owner = false; render(view('NONE')); },
      // Appli « Antenne » : le contenu le plus court (une antenne, aucune carte ni demande), les droits (ceux du maire :
      // le tarif seul), la panne de la source (antennes hors tension, puis le serveur ferme le panneau).
      antennaShort: function () { fillOperator(true); op.page = 0; pushOp(null); },
      antennaLong: function () { fillOperator(false); pushOp(null); },
      antennaCards: function (due) {
        var owed = due !== false;
        op.page = 0;
        op.requests = [];
        op.cards = [
          { id: uuid(6, 0), number: '06 10 20 30 40', holder: 'Maëlys', state: 'ACTIVE', unpaid: owed ? 14 : 0 },
          { id: uuid(6, 1), number: '06 11 21 31 41', holder: '', state: 'ACTIVE', unpaid: 0 },
          { id: uuid(6, 2), number: '06 12 22 32 42', holder: mock.ownerName, state: 'ACTIVE', unpaid: 0 },
          { id: uuid(6, 3), number: '06 13 23 33 43', holder: 'Capitaine_Barbe_', state: 'SUSPENDED',
            unpaid: owed ? 28 : 0 },
          { id: uuid(6, 4), number: '06 14 24 34 44', holder: '', state: 'DEACTIVATED', unpaid: 0 }
        ];
        pushOp(null);
      },
      antennaRights: function (cards, tariff) { op.rights = { cards: cards !== false, tariff: tariff !== false };
        pushOp(null); },
      antennaPower: function (on) {
        for (var i = 0; i < op.antennas.length; i++) { op.antennas[i].state = on === false ? 'NO_POWER' : 'RUNNING'; }
        pushOp(null);
      },
      antennaClosedByServer: function () { op.open = false; clearInterval(op.timer); window.phone.antenna(null); },
      battery: function (pct) { mock.battery = pct; render(view('NONE')); },
      // Lot T3 : phoneMock.unlocked() (déverrouillé, sur l'accueil), incoming(numéro) (un appel qui sonne chez nous),
      // callerHangsUp() (le correspondant raccroche), noContacts() (carnet vide).
      unlocked: function () {
        mock.session++; mock.code = '1234'; mock.lock = 'UNLOCKED'; render(view('NONE'));
      },
      incoming: function (number) { telIncoming(number); },
      callerHangsUp: function () { telEnd('Appel terminé', tel.call && tel.call.phase === 'INCOMING' ? 'MISSED' : 'INCOMING'); },
      noContacts: function () { tel.contacts = []; tel.recents = []; },
      // Lot T4, tâche 6 : phoneMock.photos(n) (n photos dans la galerie), photoRemoved(i) (la i-ième retirée par l'équipe).
      photos: function (n) { mock.photoCount = n; mock.photos = undefined; },
      photoRemoved: function (i) { window.phone.photos({ kind: 'REMOVED', id: mockUuid(i) }); },
      // Retours d'essai du 27/11 : faceOpen() (ouverture par le propriétaire, visage découvert, Face ID actif),
      // faceCovered() (même ouverture, tête couverte), nobody() (personne à proximité), crowd() (16 personnes).
      faceOpen: function () {
        mock.session++; mock.code = mock.code || '1234'; mock.faceId = true; mock.lock = 'UNLOCKED';
        render(view('FACE_UNLOCKED'));
      },
      faceCovered: function () {
        mock.session++; mock.code = mock.code || '1234'; mock.faceId = true; mock.lock = 'LOCKED';
        render(view('FACE_NOT_RECOGNIZED'));
      },
      nobody: function () { mock.nearby = []; },
      crowd: function () {
        mock.nearby = [];
        for (var i = 0; i < 16; i++) { mock.nearby.push({ id: 200 + i, name: i % 3 ? 'Joueur_' + i : 'Abcdefghijklmnop' }); }
      }
    };
  }

  // ------------------------------------------------------------------------------------------- Démarrage

  window.phone = { render: render, antenna: antenna, antennaStatus: antennaStatus, call: onCall, directory: directory,
    key: gameKey, share: onShare, messages: onMessages, photos: onPhotos, echo: onEcho, voice: onVoice, escape: mxEscape,
    shadow: onShadow, store: onStore, town: onTown };

  function start() {
    $('pad').classList.add('pad-park');
    $('lock-slot').appendChild($('pad'));
    phoneEl.addEventListener('click', onTap);
    document.addEventListener('keydown', onKey);
    document.addEventListener('focusin', reportTextFocus);
    document.addEventListener('focusout', function () { setTimeout(reportTextFocus, 0); });
    $('settings-scroll').addEventListener('scroll', onScroll, { passive: true });
    $('sim-scroll').addEventListener('scroll', function () { scheduleLayout(150); }, { passive: true });
    $('ant-scroll').addEventListener('scroll', function () { scheduleLayout(150); }, { passive: true });
    window.addEventListener('resize', function () { lastLayout = ''; scheduleLayout(100); });
    setInterval(tickClock, 1000);
    setInterval(tickLockout, 250);
    setInterval(tickCall, 250);
    $('tel-scroll').addEventListener('scroll', function () { scheduleLayout(150); }, { passive: true });
    $('share-scroll').addEventListener('scroll', function () { scheduleLayout(150); }, { passive: true });
    $('msg-scroll').addEventListener('scroll', function () { scheduleLayout(150); }, { passive: true });
    $('ph-scroll').addEventListener('scroll', function () { scheduleLayout(150); }, { passive: true });
    $('ec-scroll').addEventListener('scroll', function () { scheduleLayout(150); }, { passive: true });
    $('ec-pick-scroll').addEventListener('scroll', function () { scheduleLayout(150); }, { passive: true });
    $('ec-input').addEventListener('input', onEchoInput);
    $('om-home').addEventListener('scroll', function () { scheduleLayout(150); }, { passive: true });
    Array.prototype.forEach.call(document.querySelectorAll('.mi-app .mi-body'), function (body) {
      body.addEventListener('scroll', function () { scheduleLayout(150); }, { passive: true });
    });
    $('om-channel-view').addEventListener('scroll', function () { scheduleLayout(150); }, { passive: true });
    $('om-pseudo').addEventListener('input', onShadowInput);
    $('om-channel').addEventListener('input', onShadowInput);
    $('om-input').addEventListener('input', onShadowInput);
    $('mt-scroll').addEventListener('scroll', function () { scheduleLayout(150); }, { passive: true });
    $('nform-scroll').addEventListener('scroll', function () { scheduleLayout(150); }, { passive: true });
    $('mt-input').addEventListener('input', onMsgInput);
    $('nt-input').addEventListener('input', onNoteInput);
    setInterval(tickMsg, 500);
    if (mockMode && window.oneforall) {
      startMock();
    }
    send({ a: 'ready' });
  }

  if (window.oneforall) {
    window.oneforall.onReady(start);
  } else if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', start);
  } else {
    start();
  }
})();
