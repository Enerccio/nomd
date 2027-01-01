// The Slovak text of the printed guide to the iPhone app: the pages of guide/en.mjs (guide/build.mjs explains the marks). The app's own words
// stand in {{…}} by their English key and are replaced by what the Slovak app shows.
export default {
  title: 'nomd v iPhone',
  subtitle: 'Návod na aplikáciu krok za krokom',
  edition: 'Osoby, potraviny a hodnoty na obrázkoch sú vymyslené.',
  contents: 'Obsah',
  cover: ['foods', 'diary', 'inventory'],
  pages: [
    { chapter: 'Prvé kroky', title: 'Čo je nomd', layout: 'side', figs: [{ img: 'login', cap: 'Prvá obrazovka: pripojenie k serveru' }], text: `
      nomd je váš denník jedla. Zapisujete si, čo ste zjedli, a aplikácia spočíta kalórie, bielkoviny, sacharidy, tuky, vitamíny a minerály. Uchováva aj vaše recepty, zásoby jedla doma a merania.
      Vaše údaje sú uložené na **vašom vlastnom serveri**, nie v telefóne. Ten istý denník vidíte na webe, na tablete aj v iPhone.
      ## Inštalácia aplikácie
      1. Nainštalujte si z App Store aplikáciu **TestFlight**.
      2. Otvorte pozvánku, ktorú ste dostali, a ťuknite na **Prijať** a potom na **Inštalovať**.
      3. Na ploche sa objaví aplikácia **nomd**.
      TestFlight vás upozorní na nové verzie. Zapnite si v ňom automatické aktualizácie a nemusíte sa o nič starať.
      ## Prihlásenie
      1. Najjednoduchší je QR kód: na počítači otvorte nomd a v ňom **Nastavenia → Kľúče API → Spárovať zariadenie**.
      2. V telefóne ťuknite na {{Scan the server's QR code}} a namierte fotoaparát na kód.
      Bez kódu vyplňte {{Server}}, {{Login}} a {{Password}} a ťuknite na {{Log in}}. Telefón si vás zapamätá, takže to urobíte iba raz.` },
    { title: 'Ako sa v aplikácii vyznať', layout: 'side', figs: [{ img: 'diary', marks: [[1, 17, 88.6], [2, 33, 88.6], [3, 49.5, 88.6], [4, 66.5, 88.6], [5, 83.3, 88.6], [6, 16.3, 14], [7, 49.5, 14], [8, 83.3, 14]] }], text: `
      Päť tlačidiel dole prepína medzi časťami aplikácie:
      - (1) {{Diary}}: čo ste jedli dnes a v iné dni
      - (2) {{Foods}}: vaše potraviny, recepty a doplnky
      - (3) {{Inventory}}: jedlo doma, nákupy a bločky
      - (4) {{Statistics}}: grafy, priemery a zhodnotenia
      - (5) {{More}}: kuchynské náčinie, krvné testy, zdieľanie a nastavenia
      V hornej časti denníka:
      - (6) šípky vedú na predchádzajúci a nasledujúci deň
      - (7) ťuknutím na názov dňa otvoríte kalendár
      - (8) lupa hľadá v denníku a **+** niečo pridá
      ## Dobré vedieť
      - Červené číslo na tlačidle znamená, že tam na vás niečo čaká.
      - Keď zoznam potiahnete prstom nadol, načíta sa znova.
      - Potiahnutím riadka doľava alebo doprava uvidíte, čo sa s ním dá robiť.
      - Kam sa píše číslo, môžete napísať aj výpočet, napríklad *144/30* alebo *3×60*.` },
    { chapter: 'Denník', title: 'Váš deň na jeden pohľad', layout: 'side', figs: [{ img: 'diary', marks: [[1, 34, 22], [2, 53, 25], [3, 50, 39.2], [4, 50, 47.4], [5, 25.3, 59.3], [6, 45, 67.9]] }], text: `
      Prvý rámček hovorí, ako sa deň vyvíja:
      - (1) koľko kalórií vám dnes ešte **zostáva**
      - (2) čo ste zjedli, čo ste spálili cvičením a aký je rozpočet dňa
      - (3) bielkoviny, sacharidy, tuky a vláknina oproti cieľom; oranžová znamená mimo cieľa
      ## Voda
      - (4) koľko ste vypili z denného cieľa; svetlejšia časť pruhu je voda obsiahnutá v jedle
      - (5) za každý pohár ťuknite na tlačidlo s **+** a mililitrami; **−** jeden uberie, šípka ponúkne iné veľkosti a ceruzkou nastavíte presné množstvo
      Cieľ je odporúčaný podľa vášho tela. Vlastný si nastavíte v {{More}} → {{Body and daily energy}}.
      ## Jedlá
      (6) Nižšie sú jedlá dňa, každé so svojou hmotnosťou a kalóriami a pod ním jeho potraviny.
      ! Nový deň sa začína o štvrtej ráno, takže neskorá večera ešte patrí k predchádzajúcemu dňu.` },
    { title: 'Pridanie potraviny', figs: [
      { img: 'diary-add', cap: '**1.** Pod jedlom ťuknite na {{Add food}}. Prvé sú potraviny, ktoré ste mali nedávno.' },
      { img: 'diary-add-search', cap: '**2.** Napíšte názov. Najprv sú vaše potraviny, potom databázy.' },
      { img: 'diary-amount', cap: '**3.** Nastavte množstvo a jednotku a ťuknite na {{Log}}.' }], text: `
      Toto budete robiť najčastejšie. Stačia tri kroky:`, after: `
      - **Množstvo a jednotka:** vyberte gramy alebo porciu, napríklad *1 téglik* alebo *1 krajec*. Kalórie pod tým sa menia, ako píšete.
      - **Jedlo doma:** ak máte potravinu v zásobách, ťuknite na polovicu balenia alebo celé balenie. {{Take from the inventory}} ju potom odráta z vašich zásob.
      - **Plánované jedlo:** pri tom, čo chcete zjesť neskôr, zapnite {{Planned}}. V budúcich dňoch je to zapnuté vždy.` },
    { title: 'Skenovanie čiarového kódu', layout: 'side', figs: [{ img: 'diary-plus', cap: 'Ponuka **+** v hornej časti denníka' }], text: `
      Pri balených potravinách je čiarový kód rýchlejší než písanie.
      1. Ťuknite na {{Add food}}.
      2. Ťuknite na tlačidlo čiarového kódu vedľa hľadania.
      3. Namierte fotoaparát na kód. Potravina sa nájde sama.
      4. Skontrolujte množstvo a ťuknite na {{Log}}.
      Ak kód nikto nepozná, aplikácia vám to povie. Potravinu potom nájdite podľa názvu, alebo ju vytvorte z fotiek etikety (pozrite *Nová potravina*).
      ## Ponuka +
      Pod **+** v hornej časti denníka je všetko, čo sa dá k dňu pridať:
      - {{Add food}}
      - {{Log by words or photos}}
      - {{Add exercise}}
      - {{Add a measurement}}
      ! Pri prvom použití sa iPhone opýta, či smie nomd používať fotoaparát. Povoľte to: bez toho skenovanie ani fotky nefungujú.` },
    { title: 'Zmena, presun a odstránenie', figs: [
      { img: 'diary-entry', cap: 'Potravinu v denníku zmeníte ťuknutím.' },
      { img: 'diary-swipe-left', cap: 'Potiahnutie doľava: {{Move}} alebo {{Delete}}.' },
      { img: 'diary-swipe-right', cap: 'Potiahnutie doprava: {{Copy}}, {{Group}} a pri plánovanom jedle {{Eaten}}.' }], text: `
      Nič nie je definitívne: každý riadok denníka sa dá neskôr opraviť.`, after: `
      - **Ťuknutím** záznam otvoríte: zmeňte množstvo, jedlo alebo čas a potom {{Save}}. {{Replace food…}} dá na jeho miesto inú potravinu a hmotnosť ponechá.
      - **Riadok podržte** a potiahnite inam, aj do iného jedla.
      - **Plánované jedlo** je napísané kurzívou. Keď ho zjete, potiahnite ho doprava a ťuknite na {{Eaten}}.` },
    { title: 'Celé jedlá', layout: 'side', figs: [{ img: 'diary-meal-menu', cap: 'Ponuka jedla' }], text: `
      Okrúhle tlačidlo s tromi bodkami vedľa názvu jedla pracuje s celým jedlom naraz.
      - {{Copy the meal to}}: skopíruje ho do iného jedla alebo na iný deň ({{Another day…}}). Hodí sa, keď máte každý deň rovnaké raňajky.
      - {{Copy to today}}: v staršom dni prenesie jeho jedlo do dneška.
      - {{Share…}}: ponúkne jedlo inému človeku na vašom serveri.
      ## Vynechanie jedla
      Pri prázdnom jedle má to isté tlačidlo {{Skip the meal}} a {{Plan to skip the meal}}. nomd potom vie, že ste ho vynechali zámerne a nezabudli ste ho zapísať.
      ## Skupiny potravín
      Potraviny, ktoré patria k sebe, napríklad šalát, môžu byť jedna skupina:
      1. Jednu z nich potiahnite doprava a ťuknite na {{Group}}.
      2. Označte ostatné a napíšte názov, napríklad *Šalát*.
      3. Ťuknite na {{Save}}.
      Skupina ukazuje vlastný súčet. Ťuknutím na ňu ju premenujete alebo použijete {{Disband the group}}.` },
    { title: 'Zápis slovami alebo fotkami', layout: 'side', figs: [{ img: 'diary-words', cap: 'Správa a návrh, ktorý z nej vznikol' }], text: `
      Namiesto hľadania jednoducho povedzte, čo ste jedli. Potraviny za vás nájde asistent (umelá inteligencia).
      1. Ťuknite na **+** a {{Log by words or photos}}.
      2. Napíšte napríklad *2 vajcia, krajec chleba s maslom a káva*, alebo odfoťte tanier, obal či kuchynskú váhu.
      3. Odošlite to šípkou.
      4. Pozrite si {{Proposal}}. Ťuknutím na riadok môžete použiť {{Change the amount}} alebo {{Remove}}.
      5. Tlačidlom pod návrhom ho zapíšete.
      **Kým to nepotvrdíte, nič sa nezapíše.** Ak niečo nesedí, napíšte to asistentovi: *káva bola bez mlieka*.
      ! Z fotky asistent množstvo iba odhaduje. Ak chcete presné číslo, položte jedlo na kuchynskú váhu a odfoťte aj jej displej.
      Kým premýšľa, môžete prejsť do inej aplikácie. Odpoveď na vás počká.` },
    { title: 'Doplnky, cvičenie a merania', figs: [
      { img: 'diary-lower', cap: 'Cvičenie a merania dňa' },
      { img: 'diary-exercise', cap: 'Aktivitu nájdete podľa názvu.' },
      { img: 'diary-measurement', cap: 'Vyberte meranie a napíšte hodnotu.' }], text: `
      V denníku sú pod jedlami. Uvidíte ich, keď sa posuniete nižšie.`, after: `
      - **{{Supplements}}:** keď ste ich užili, zapnite prepínač. Čo patrí spolu, nastavíte v {{More}} → {{Supplements}}.
      - **{{Add exercise}}:** vyberte aktivitu a napíšte minúty. Energiu nechajte prázdnu a vypočíta sa z vašej hmotnosti.
      - **{{Add a measurement}}:** hmotnosť, telesný tuk, krvný tlak a ďalšie. Fotka postavy môže byť {{Private}}.
      ! Máte hodinky alebo inteligentnú váhu? Zapnite {{Apple Health}} v {{More}} a merania prídu samy.` },
    { title: 'Poznámky, vyhodnotenie a otázky', figs: [
      { img: 'diary-notes', cap: 'Koniec denníka' },
      { img: 'diary-evaluation', cap: 'Vyhodnotený deň' },
      { img: 'diary-ask', cap: 'Otázka na denník' }], text: `
      Na konci stránky dňa si môžete napísať poznámku alebo nechať asistenta, aby sa na deň pozrel.`, after: `
      - {{Write a note}}: čokoľvek, čo si chcete o dni zapamätať.
      - {{Evaluate the day}}: krátke zhodnotenie toho, čo ste jedli, s návrhmi.
      - {{My opinion for the evaluator}}: povedzte mu, čo má vziať do úvahy, napríklad že ste boli chorí.
      - {{Ask about the diary}}: pýtajte sa vlastnými slovami, napríklad *Z čoho mám dnes najviac bielkovín?*
      - {{What should I eat?}} Nápady z jedla, ktoré máte doma.
      ! Asistent sa môže mýliť. Nie je lekár: o svojom zdraví sa poraďte s lekárom.` },
    { title: 'Dokončenie dňa, dovolenka a cheat meal', layout: 'side', figs: [{ img: 'diary-holiday', cap: 'Dovolenka: rozpočet stúpol na to, čo spálite.' }], text: `
      Toto sú posledné tlačidlá na stránke dňa.
      ## Dokončenie dňa
      {{Finish the day}} hovorí, že je všetko zapísané. Deň sa potom nedá omylom zmeniť; odomkne ho {{Reopen the day}}. S dokončenými dňami sú priemery a zhodnotenia presnejšie.
      ## Dovolenka
      {{Holiday}} zvýši rozpočet dňa na to, čo za deň spálite, takže si hmotnosť udržíte a nechudnete. Označte každý deň, pokojne aj dopredu. Naspäť to vezme {{Take back the holiday}}.
      ## Cheat meal
      {{Cheat meal}} je na oslavu alebo večeru v reštaurácii. Čo zjete nad rozpočet, sa rozdelí na nasledujúcich 7 dní, ktoré budú mať rozpočet o niečo nižší. {{Repay early}} odráta z jedného dňa viac.
      ## Ušetrené kalórie
      Zostali v dokončenom dni kalórie? {{Save calories}} ich presunie na nasledujúci deň. Funguje to iba pre dnešok a včerajšok, a nie dva dni po sebe.` },
    { title: 'Ako nájsť starší deň', figs: [
      { img: 'diary-calendar', cap: 'Ťuknite hore na deň, vyberte iný a ťuknite na {{Open}}.' },
      { img: 'diary-search', cap: 'Hľadanie: kedy som to mal naposledy?' }], text: `
      **Podľa dátumu:** ťuknite na názov dňa v hornej časti denníka. Naspäť vás vráti {{Today}} v kalendári.
      **Podľa potraviny:** ťuknite na lupu, napíšte slovo z názvu a potom {{Search}}. Hľadanie môžete zúžiť dátumom, jedlom alebo kalóriami. Ťuknutím na výsledok otvoríte jeho deň.` },
    { chapter: 'Potraviny a recepty', title: 'Vaše potraviny', figs: [
      { img: 'foods', cap: 'Vaše vlastné potraviny' },
      { img: 'foods-page', cap: 'Stránka potraviny' },
      { img: 'foods-all', cap: 'Všetky potraviny aj s databázami' }], text: `
      V časti {{Foods}} sú vaše vlastné potraviny, {{Recipes}} a {{Supplements}}. Prepínate medzi nimi hore. Keď zoznam trochu potiahnete nadol, objaví sa políčko, ktoré ho filtruje.`, after: `
      - **Ťuknutím na potravinu** otvoríte jej stránku: všetky živiny, porcie, fotky a poznámky. {{Log}} ju zapíše do denníka.
      - **Lupa vľavo hore** otvorí {{All foods}}, kde hľadáte aj v databázach potravín.
      - **Ponuka hľadania vedľa nej** má {{Advanced search}} a {{Find with AI}}: opíšte, čo hľadáte.
      - **Šípky** zoznam zoradia, napríklad podľa názvu, energie alebo od najnovších.` },
    { title: 'Nová potravina', figs: [
      { img: 'foods-plus', cap: 'Ponuka **+** v potravinách' },
      { img: 'foods-new', cap: 'Potravina vyplnená ručne' }], text: `
      Keď sa výrobok nedá nikde nájsť, vytvorte si ho: v časti {{Foods}} ťuknite na **+**.
      ## Z fotiek etikety (jednoduchšie)
      1. Vyberte {{Foods from label photos}}.
      2. Odfoťte prednú stranu a tabuľku výživových hodnôt.
      3. Odošlite ich. Asistent potravinu vyplní; čísla porovnajte s obalom.
      ## Ručne
      1. Vyberte {{New food}} a napíšte {{Name}}.
      2. Opíšte hodnoty z etikety. Platia na 100 g.
      3. Použite {{Add a portion}}, napríklad *1 krajec* a jeho gramy, a ťuknite na {{Save}}.
      ! Hodnotu, ktorá na etikete nie je, nechajte prázdnu. Prázdne znamená *nevie sa*, a to nie je to isté ako 0.` },
    { title: 'Recepty', figs: [
      { img: 'recipes', cap: 'Vaše recepty' },
      { img: 'recipe-page', cap: 'Stránka receptu' },
      { img: 'recipe-edit', cap: 'Zmena ingrediencií' }], text: `
      Recept spočíta svoje ingrediencie, takže ich nemusíte zakaždým zapisovať po jednej.`, after: `
      1. V časti {{Foods}} ťuknite na **+** a {{New recipe}} a napíšte názov.
      2. Ťuknite na {{Add an ingredient}}, nájdite potravinu a nastavte množstvo. Zopakujte pre ostatné.
      3. Hotové jedlo odvážte a napíšte ako {{Final weight}}. Voda sa pri varení odparí, takže porcie budú vďaka tomu presné.
      4. Ťuknite na {{Save}}.
      {{Weighed in a pot}} za vás odráta hmotnosť hrnca. Pri vyprážanom jedle zapnite {{Deep fried}}; nasiaknutý olej sa započíta.` },
    { title: 'Asistent receptov', layout: 'side', figs: [{ img: 'recipe-assistant', cap: 'Asistent zmenil recept podľa želania.' }], text: `
      Asistent píše recept, zatiaľ čo varíte.
      1. Otvorte recept alebo nový recept a hore ťuknite na {{Assistant}}.
      2. Napíšte, čo doň ide: *200 g ryže, 2 cibule, lyžica oleja*. Poslúži aj fotka kuchynskej váhy alebo receptu z knihy.
      3. Asistent doplní ingrediencie a povie, čo urobil.
      4. Ťuknite na {{Done}}, recept skontrolujte a dajte {{Save}}.
      Zmení iba to, o čo ho požiadate, a kým recept neuložíte, nič nezostane.
      ## Čo dokáže
      - pridať, zmeniť a odstrániť ingrediencie
      - nastaviť výslednú hmotnosť a počet porcií
      - použiť iný váš recept ako ingredienciu
      - vytvoriť novú potravinu z fotky etikety` },
    { title: 'Uskladnenie uvareného', figs: [
      { img: 'recipe-storage', cap: 'Uskladnenie na stránke receptu' },
      { img: 'more-stored', cap: 'Všetko uskladnené jedlo v časti {{More}}' }], text: `
      Navarili ste na viac dní? nomd postráži, koľko zostáva a dokedy to vydrží.
      1. Otvorte recept, nájdite {{Storage}} a ťuknite na {{Store}}.
      2. Vyberte položky {{Container}} a {{Kept in}}.
      3. Nastavte, koľko jedlo {{Keeps for}}, alebo sa spýtajte cez {{Gauge with AI}}.
      Každá zapísaná porcia sa odráta. {{Weigh what is left}} je na jedenie priamo z hrnca: položte ho na váhu a nomd vypočíta, koľko ste zjedli.
      Keď sa jedlo minie, zapnite hore na stránke receptu {{Eaten up}}; keď ste ho museli vyhodiť, ťuknite na {{Thrown away}}. Samotný recept zostane.` },
    { chapter: 'Jedlo doma', title: 'Zásoby', figs: [
      { img: 'inventory', cap: 'Čo môžete urobiť a pod tým vaše jedlo' },
      { img: 'inventory-list', cap: 'Jedlo podľa miesta, s dátumami' },
      { img: 'inventory-item', cap: 'Stránka potraviny' }], text: `
      {{Inventory}} vedia, čo máte v chladničke, mrazničke a špajze a čo treba zjesť ako prvé.`, after: `
      - **Ťuknite na potravinu** a uvidíte, čo sa s ňou dá robiť: {{Open a package}}, {{Take some}}, {{Move}}, {{Ran out}} alebo {{Throw away}}.
      - **+** pridá jednu vec ručne. Nákup a bločky pridajú všetko naraz (ďalšie strany).
      - **Tlačidlo s tromi čiarkami** zoznam filtruje a zoradí, napríklad {{By date}}.
      - **{{Remind me}}** pošle ráno upozornenie, keď sa niečomu blíži dátum.
      Nemusí to byť dokonalé. Potravinu opravte, keď si všimnete, že sa nezhoduje s tým, čo je na polici.` },
    { title: 'Nákup', figs: [
      { img: 'inventory-list-shop', cap: 'Nákupný zoznam' },
      { img: 'inventory-shopping', crop: [33.5, 100], cap: 'Košík počas nákupu. Nad ním je obraz fotoaparátu.' }], text: `
      ## Nákupný zoznam
      {{Shopping list}} obsahuje, čo chcete kúpiť. **+** pridá potravinu alebo len slová. Čo chýba na naplánovaný recept, tam príde samo. Ťuknutím riadok odškrtnete; funguje to aj bez signálu.
      ## Skenovanie v obchode
      1. V časti {{Inventory}} ťuknite na {{Shopping}}. Otvorí sa fotoaparát.
      2. Mierte na jeden výrobok po druhom. Telefón zavibruje a výrobok je v košíku. Ten istý výrobok znova pridá ďalší kus.
      3. Počet opravíte cez **−** a **+**. Na ovocie a zeleninu použite {{Loose goods}}.
      4. Ťuknite na {{Shopping done}}.
      Keď výrobok nikto nepozná, aplikácia vás požiada o fotky: {{Front}}, {{Nutrition table}} a {{Date}}. Asistent ich prečíta neskôr.` },
    { title: 'Uloženie nákupu', layout: 'side', figs: [{ img: 'inventory-put', cap: 'Čo čaká na uloženie' }], text: `
      Po nákupe čaká jedlo pod položkou {{To put away}}. Číslo pri nej hovorí, koľko toho je. Chladené a mrazené je prvé.
      1. Otvorte {{Inventory}} → {{To put away}}.
      2. Pri každej potravine vyberte {{Place}}: chladnička, mraznička alebo špajza.
      3. Ak je na obale dátum, nastavte {{Date}}.
      4. Ťuknite na {{Put away}}.
      ## Rýchlejšie
      - {{Read dates from photos}}: odfoťte dátumy viacerých balení naraz a potom skontrolujte, čo sa prečítalo.
      - {{Put away all with a place}}: keď miesta už sedia.
      - {{Check and confirm}}: pri výrobku prečítanom z vašich fotiek.
      nomd si pamätá, kam ste potravinu uložili, a nabudúce ponúkne to isté miesto.` },
    { title: 'Bločky', figs: [
      { img: 'inventory-receipts', cap: 'Vaše bločky' },
      { img: 'inventory-receipt', cap: 'Čo sa z jedného prečítalo' }], text: `
      Neskenovali ste v obchode? Stačí fotka bločku.
      1. Ťuknite na {{Inventory}} → {{Receipts}} → {{Add a receipt}}.
      2. Odfoťte ho. Dlhý bloček môže mať viac fotiek, zhora nadol.
      3. Ťuknite na {{Send}}. Číta sa na serveri, takže aplikáciu môžete zavrieť.
      4. Otvorte ho a prezrite si riadky. Ťuknutím riadok opravíte, krúžkom pred ním ho vynecháte.
      5. Ťuknite na {{Add to the inventory}}.
      Čo ste už naskenovali v obchode, sa nepridá druhýkrát: iba dostane cenu. Keď opravíte, čo riadok znamená, nomd si to zapamätá pre ďalší bloček.` },
    { title: 'Čo zjesť a čo uvariť', figs: [
      { img: 'inventory-eat', cap: '{{What should I eat?}}' },
      { img: 'inventory-cook', cap: '{{What can I cook?}}' },
      { img: 'inventory-planner', cap: '{{Cooking planner}}' }], text: `
      Traja pomocníci v hornej časti zásob vychádzajú z jedla, ktoré máte doma.`, after: `
      - **{{What should I eat?}}** Navrhne niečo na teraz, najprv to, čomu sa skôr blíži dátum. {{Plan it}} alebo {{Eaten}} to zapíše do denníka.
      - **{{What can I cook?}}** Prejde vaše recepty a ukáže, koľko ich ingrediencií máte.
      - **{{Cooking planner}}** je rozhovor. Povedzte, na čo máte chuť, ťukajte na odpovede na jeho otázky a pozrite si navrhnuté jedlo. {{Confirm}} ho naplánuje a čo chýba, dá na nákupný zoznam.` },
    { title: 'Keď ste recept uvarili', figs: [
      { img: 'recipe-home', cap: 'Čo z receptu je doma' },
      { img: 'recipe-cooked', cap: 'Čo varenie odráta zo zásob' }], text: `
      Na stránke receptu časť {{At home}} hovorí, ktoré ingrediencie máte, pri ktorých je {{Missing}} a ktorých nie je dosť.
      1. Keď jedlo uvaríte, ťuknite na {{Cooked}}.
      2. Pozrite si, čo sa odráta zo zásob. Použili ste niečo iné? Vyberte to cez {{Something else at home}}.
      3. Hore ťuknite na {{Cooked}}. Potraviny sa odrátajú.
      {{Plan to cook}} je pre jedlo na iný deň: v ten deň sa ukáže v denníku a čo chýba, pôjde na nákupný zoznam.
      Ťukli ste omylom? {{Undo}} na stránke receptu všetko vráti.` },
    { chapter: 'Ako sa vám darí', title: 'Štatistiky', figs: [
      { img: 'statistics', cap: 'Série dní a graf živiny' },
      { img: 'statistics-trend', cap: 'Vaša hmotnosť a jej trend' },
      { img: 'statistics-gaps', cap: 'Čoho jete málo' }], text: `
      {{Statistics}} ukazujú {{Week}}, {{Month}}, {{3 months}} alebo {{Year}}. Vyberá sa hore.`, after: `
      - **Graf** ukazuje energiu alebo inú položku, ktorú vyberiete ako {{Nutrient}}, aj s denným priemerom.
      - **{{Weight trend}}** vyhladí denné výkyvy. Sledujte trend, nie jedno váženie.
      - **{{Nutrient gaps}}** vymenuje vitamíny a minerály, ktorých ste mali málo, a ktoré z potravín, čo už jete, by pomohli.
      - **{{Thrown away}}** na konci hovorí, koľko jedla vyšlo nazmar.` },
    { title: 'Zhodnotenia', layout: 'side', figs: [{ img: 'statistics-review', cap: 'Zhodnotenie týždňa' }], text: `
      Zhodnotenie je dlhší rozbor týždňa, mesiaca alebo ľubovoľných dní, ktorý napíše asistent.
      1. V časti {{Statistics}} ťuknite na {{Reviews}}.
      2. Vyberte {{Period}} a deň v ňom.
      3. Môžete pridať, na čo sa má pozrieť, napríklad *Jem dosť zeleniny?*
      4. Ťuknite na {{Review}}.
      Trvá to niekoľko minút. Aplikáciu môžete opustiť; zhodnotenie potom nájdete pod {{Reviews written}}. Ak ho nevidíte, potiahnite zoznam nadol.
      ## Čo v ňom je
      - ako dni vyšli oproti rozpočtu
      - vaše zvyčajné jedlá
      - porovnanie s predchádzajúcimi týždňami
      - ciele na ďalší týždeň
      ! Zhodnotenie je len také dobré, aký je denník. Dni s nezapísaným jedlom priemery znižujú.` },
    { chapter: 'Viac', title: 'Karta Viac', layout: 'side', figs: [{ img: 'more' }], text: `
      Čo potrebujete menej často, je v časti {{More}}:
      - {{Supplements}}: čo užívate spolu a kedy
      - {{Kitchenware}}: vaše hrnce a dózy s hmotnosťami
      - {{Weighing calculator}}: jedlo odvážené v hrnci
      - {{Stored food}}: čo ste uvarili a uskladnili
      - {{Bloodwork}}: výsledky vašich krvných testov
      - {{Sharing}}: potraviny a recepty od iných a vaše pre nich
      - {{Body and daily energy}}: výška, cieľová hmotnosť, aktivita a limit kalórií
      - {{Nutrient targets}}: vaše minimá a maximá
      - {{Apple Health}}: merania z hodiniek alebo váhy
      - {{Log out}}: odpojí telefón od servera
      Niektoré veci sa nastavujú iba na webe: ciele živín, názvy jedál a asistent.` },
    { title: 'Doplnky, ktoré užívate pravidelne', figs: [
      { img: 'more-stacks', cap: 'Vaše doplnky podľa času' },
      { img: 'more-stack', cap: 'Čo v jednej položke je a kedy' }], text: `
      Vitamíny a iné doplnky, ktoré užívate spolu, sú jedna položka, napríklad *Ráno*. V denníku potom zapnete jediný prepínač.
      1. Najprv doplnky vytvorte v časti {{Foods}}: **+** → {{New supplement}}. Hodnoty opíšte z obalu.
      2. Otvorte {{More}} → {{Supplements}} a ťuknite na **+**.
      3. Napíšte názov, pridajte doplnky a nastavte, koľko z každého.
      4. Vyberte {{Days}} a {{Time}} a ťuknite na {{Save}}.
      So zapnutým {{Logs itself}} sa položka v každý taký deň zapíše do denníka bez vás. Použite to len na to, na čo nikdy nezabudnete.` },
    { title: 'Kuchynské náčinie a váženie', figs: [
      { img: 'more-kitchenware', cap: 'Vaše hrnce a dózy' },
      { img: 'more-piece', cap: 'Jeden hrniec: hmotnosť a pokrievka' },
      { img: 'more-weighing', cap: 'Kalkulačka odráta hrniec.' }], text: `
      Hmotnosti prázdnych hrncov si uložíte raz a už nikdy nemusíte hrniec vyprázdniť, aby ste odvážili, čo v ňom je.`, after: `
      1. Otvorte {{More}} → {{Kitchenware}}, ťuknite na **+** a {{New piece}}. Vyplňte názov, {{Empty weight}} a {{Lid weight}}.
      2. Keď chcete jedlo odvážiť, otvorte {{Weighing calculator}} a vyberte {{Pot}}.
      3. Položte hrniec s jedlom na váhu a napíšte, čo {{The scale shows}}. Ak je na ňom pokrievka, zapnite {{With the lid}}.
      Aplikácia ukáže, koľko váži samotné jedlo. Tá istá kalkulačka je v úprave receptu pod {{Weighed in a pot}}.` },
    { title: 'Krvné testy', figs: [
      { img: 'more-bloodwork', cap: 'Správy a hodnoty' },
      { img: 'more-marker', cap: 'Ako sa jedna hodnota menila' }], text: `
      {{Bloodwork}} uchovávajú vaše výsledky z laboratória pokope. Hodnoty mimo rozsahu laboratória sú červené.
      1. Ťuknite na **+**.
      2. {{Read from photos or a PDF}}: odfoťte správu alebo vyberte PDF z laboratória. Prečítané hodnoty porovnajte s papierom a potom {{Save}}.
      3. Alebo {{Enter by hand}}: deň, laboratórium a pre každú hodnotu {{Add a result}}.
      Ťuknutím na hodnotu uvidíte jej vývoj v grafe. Prerušované čiary sú rozsah laboratória.
      ! nomd výsledky iba uchováva. Čo znamenajú, vám povie lekár.` },
    { title: 'Zdieľanie s inými', figs: [
      { img: 'more-sharing', cap: 'Ponuky pre vás a čo ste zdieľali' },
      { img: 'more-offer', cap: 'Ponuka od iného človeka' },
      { img: 'more-share', cap: 'Ponúknutie vlastnej potraviny' }], text: `
      Ľudia na tom istom serveri si môžu navzájom dávať potraviny, recepty a jedlá.`, after: `
      - **Keď chcete niečo ponúknuť,** otvorte potravinu alebo recept a dole ťuknite na {{Share…}}, napíšte prihlasovacie meno druhého človeka a ťuknite na {{Offer}}.
      - **Keď niekto ponúkne niečo vám,** na {{More}} sa objaví číslo. Otvorte {{Sharing}}, ťuknite na ponuku a vyberte {{Accept}} alebo {{Decline}}.
      - **Čo prijmete, je vaša vlastná kópia.** Meňte ju, ako chcete; u druhého človeka zostane všetko po starom.
      - **Keď to druhý vylepší,** môže poslať aktualizáciu. {{Update mine}} nahradí vašu kópiu, {{Add as new}} ponechá obe.` },
    { title: 'Vaše telo a limit kalórií', figs: [
      { img: 'more-body', cap: 'Čo o vás nomd vie' },
      { img: 'more-body-limit', cap: 'Čo z toho vypočíta' }], text: `
      Rozpočet dňa vychádza z týchto čísel, preto ich vyplňte ako prvé: {{More}} → {{Body and daily energy}}.
      1. Nastavte {{Sex}}, {{Age}} a {{Height}} a ťuknite na {{Record the weight}}.
      2. Vyberte položku {{Activity}}, ktorá zodpovedá bežnému dňu.
      3. Napíšte {{Target weight}} a zapnite {{Limit from the target weight}}, alebo zadajte vlastný {{Daily limit}}.
      4. Ťuknite na {{Save}}.
      Pod {{Computed}} je, čo telo spáli v pokoji ({{BMR}}), čo spáli za celý deň ({{TDEE}}), váš limit a kedy by ste dosiahli cieľ.` },
    { title: 'Ciele a Apple Health', figs: [
      { img: 'more-targets', cap: 'Vaše ciele živín' },
      { img: 'more-health', cap: 'Synchronizácia s Apple Health' }], text: `
      **{{Nutrient targets}}** ukazujú vaše denné minimá a maximá. Menia sa na webe.
      **{{Apple Health}}** prinesie hmotnosť, spánok, tep a tréningy, aj z hodiniek alebo váhy, ktoré zapisujú do aplikácie Zdravie.
      1. Otvorte {{More}} → {{Apple Health}} a zapnite {{Sync with Apple Health}}.
      2. iPhone sa opýta, čo smie nomd čítať. Povoľte, čo chcete mať v denníku.
      3. {{Sync now}} údaje hneď načíta; neskôr sa to deje samo.
      {{Write nutrition to Health}} funguje opačne: iné aplikácie potom vidia, čo ste jedli.` },
    { chapter: 'Keď niečo nefunguje', title: 'Bez signálu a iná pomoc', layout: 'text', text: `
      ## Bez pripojenia k serveru
      Denník funguje ďalej. Rámček hore hovorí {{No connection to the server}} a čo zapíšete, zostane v telefóne a odošle sa neskôr. Zapisovať môžete potraviny, ktoré ste už mali, vodu, cvičenie, merania a poznámky. Funguje aj nákupný zoznam a skenovanie v obchode.
      Hľadanie v databázach potravín, asistent a zmeny potravín a receptov pripojenie potrebujú. **Kým zmeny čakajú na odoslanie, neodhlasujte sa:** stratili by sa.
      ## Aplikácia sa zavrela, keď som písal
      Otvorte tú istú vec znova. Váš text tam je s označením {{Restored where you left off}}. Nedokončené potraviny a recepty sú aj navrchu v časti {{Foods}} pod {{Not saved}}. Fotky, ktoré ste ešte neodoslali, sa neuchovajú.
      ## Niečo som omylom odstránil
      Odstránené potraviny a záznamy idú do koša. Obnovíte ich na webe v časti **Kôš**.
      ## Deň sa nedá zmeniť
      Je dokončený. Na konci jeho stránky ťuknite na {{Reopen the day}}.
      ## Potravina nemá kalórie
      Jej hodnoty nie sú známe. Otvorte ju, ťuknite na {{Change}} a doplňte ich z obalu, alebo použite inú potravinu.
      ## Asistent neodpovedá
      Potrebuje server a pripojenie. Skúste {{Try again}}, alebo potravinu nájdite a zapíšte ručne. Ak to trvá dlho, povedzte to človeku, ktorý sa stará o server.
      ## Mám nový telefón
      Nainštalujte aplikáciu cez TestFlight a znova sa prihláste. Denník je na serveri, takže sa nič nestratí.
      ## Nefunguje fotoaparát
      Otvorte v iPhone **Nastavenia → Apky → nomd** a zapnite **Kamera**.` },
  ],
};
