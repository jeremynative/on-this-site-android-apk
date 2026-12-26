/* Public guided routes shared by desktop and mobile. */
window.NLI_GUIDED_LEARNING_PATH_SEEDS = [
      // The intro lesson (Jeremy, 2026-12-24: "an essentials of Long Island's native history, what happened here, things
      // that people need to know"). First in Learn, and what the first-ever visit is offered (shared-first-visit.js). Its
      // screens are plain reading, one picture and a few sentences each, without the classroom tasks of the other paths
      // (intro in shared-learning-guide.js). Every fact stands with its sources on the page its stop links to. It is not in
      // the CMS: a path there with this slug would take its place.
      {
        title: "Start Here: Native Long Island",
        slug: "start-here",
        intro: true,
        short_description: "Who the Native people of Long Island are, what happened here, and where they are today.",
        theme: "start",
        estimated_time_minutes: 5,
        badge_name: "Start Here Completed",
        key_questions: [],
        sensitivity_level: "general",
        sort_order: 0.5,
        stops: [
          { site_slug: "montaukett-ancestral-land", title: "Long Island is Native land", view: "island",
            why: "Long before there were towns and highways, Native people lived all over this island. They fished its bays, planted its fields and gave its places names, and many of those names are still on the road signs. They have always lived here, and they still do.",
            picture: "assets/images/learn/start-montauk.webp", caption: "Montauk, Montaukett land. Photo: Jeremy Dennis" },
          { site_slug: "matinecock", title: "Many peoples, one island", view: "island",
            why: "There was never one single tribe here. Families lived in many villages, and each village ran its own affairs. Marriage and the water tied them together. You may already know some of their names from today's map: Canarsie, Rockaway, Massapequa, Matinecock, Setauket, Shinnecock, Montauk. Shinnecock, Unkechaug, Montaukett, Setalcott and Matinecock people, tribal members and descendants, are still here today.",
            picture: "assets/images/on-this-date/matinecock-way-corner.webp", caption: "Matinecock Way in Little Neck, Queens. Photo: Jeremy Dennis" },
          { site_slug: "fort-corchaug", title: "Living with the water",
            why: "In the warm months families lived by the water. They fished, gathered clams and oysters, and grew corn, beans and squash. In winter they moved into the shelter of the woods and hunted deer. From purple and white shell they made wampum, beads that sealed agreements between nations and helped people remember what was said. Some were made here, at Fort Corchaug.",
            picture: "assets/images/learn/start-fort-corchaug.webp", caption: "Fort Corchaug in Cutchogue. Photo: Jeremy Dennis" },
          { site_slug: "conscience-point", title: "The English arrive",
            why: "English families came ashore in 1640, by local memory at this very spot. It was Shinnecock land. They began the town of Southampton here, and more towns followed. The English wrote papers that said the land was sold. In the paper for East Hampton, in 1648, Native leaders kept the right to fish, to hunt and to gather shells for wampum. But the towns grew, and Native families were left with less and less of their land.",
            picture: "assets/images/learn/start-conscience-point.webp", caption: "Conscience Point in Southampton. Photo: Jeremy Dennis" },
          { site_slug: "shinnecock-hills-golf-club", title: "How the Shinnecock Hills were taken",
            why: "In 1703 the town of Southampton leased these hills to the Shinnecock for a thousand years. In 1859 men of the town asked New York State to end the lease, and sent a paper with Shinnecock names on it. Shinnecock people answered that names had been forged. The State ended the lease anyway, and two years later the hills were sold for about $2 an acre. A world-famous golf course stands on them now. Shinnecock men helped build it.",
            picture: "assets/images/learn/start-shinnecock-hills.webp", caption: "Shinnecock Hills Golf Club. Photo: Jeremy Dennis" },
          { site_slug: "indian-fields", title: "Told they no longer existed",
            why: "In 1879 a rich man from Brooklyn bought Montauk, with Montaukett families still living on it. They were promised yearly money and summers back home if they moved away. Then their houses were burned. They went to court to get their land back. In 1910, with some 300 Montaukett people in the courtroom, a judge said that their tribe was gone. They are still here, and they are still asking New York State to put it right.",
            picture: "assets/images/learn/start-indian-fields.webp", caption: "Indian Fields in Montauk. Photo: Jeremy Dennis" },
          { site_slug: "shinnecock-powwow-grounds", title: "Still here",
            why: "Native people live all over Long Island today. The Shinnecock in Southampton and the Unkechaug in Mastic govern their own land. Montaukett, Matinecock and Setalcott families live across the island. Every Labor Day weekend the Shinnecock hold a powwow here, four days of dance and song, and everyone is welcome.",
            picture: "assets/images/on-this-date/powwow-grounds-night.webp", caption: "A fire at the Shinnecock powwow grounds. Photo: Jeremy Dennis" }
        ]
      },
      {
        title: "Sovereignty and Tribal Governance",
        slug: "sovereignty-tribal-governance",
        short_description: "Leadership, land, law, recognition, jurisdiction, and Native government across Long Island.",
        long_intro: "This route follows Native leaders and communities as they negotiated, governed, defended land, and asserted jurisdiction from the seventeenth century to the present. Shinnecock is federally recognized; Unkechaug is recognized in New York law; Montaukett and Matinecock communities continue to organize and pursue recognition and land justice. Those legal categories are different, and none of them creates or erases Native identity.",
        theme: "sovereignty",
        estimated_time_minutes: 30,
        recommended_grades: "Grades 7+",
        badge_name: "Sovereignty and Governance Path Completed",
        key_questions: [
          "How did Native leaders protect land and community authority within colonial legal systems?",
          "What is the difference between community continuity, state recognition, and federal acknowledgment?",
          "How do taxation, land use, and economic development become questions of jurisdiction?"
        ],
        sensitivity_level: "educational",
        sort_order: 1,
        stops: [
          ["mechowodt-treaty-reserved-rights-landscape-1639", "Mechowodt's agreement retained planting, fishing, hunting, and residence rights. It shows Native diplomacy working to protect community life, even when colonial documents tried to turn shared landscapes into property.", "Which rights did Mechowodt insist should continue after the agreement?"],
          ["shinnecock-indian-reservation", "Shinnecock leaders appear as a council in the 1640 Southampton agreement. The Nation later adapted the state-created trustee system, completed federal acknowledgment in 2010, and adopted a constitution that protects sovereignty, land, resources, culture, and self-determination.", "How can a government change its form while the nation and its responsibilities continue?"],
          ["unkechaug-indian-reservation", "Sachem Tobacus's 1690 right-of-way agreement shows that outsiders still sought Unkechaug consent to cross the Mastic peninsula. The 1700 Poospatuck land grant helped preserve a continuing homeland whose government is recognized in New York law.", "What does a right-of-way agreement reveal about who held authority over the land?"],
          ["shinnecock-hills-golf-club", "Shinnecock leaders negotiated a 1,000-year lease covering Shinnecock Hills, Neck, and Sebonac in 1703. The 1859 transfer that removed most of the Hills from Shinnecock control remains central to the Nation's history of land defense.", "How did colonial and state law turn a long-term lease into dispossession?"],
          ["indian-fields", "Indian Fields remained a center of Montaukett life as families defended land and community identity. Later court and recognition struggles show why a government declaring a people absent cannot erase kinship, leadership, memory, or continued nationhood.", "Who has the authority to decide whether an Indigenous nation continues to exist?"],
          ["cove-realty-site", "In the 1950s, Shinnecock community members organized through the Shinnecock Indian Community Group when a developer began building along the reservation's northern boundary. Their legal and physical defense forced the company from the land.", "How did community organization make sovereignty visible at a disputed boundary?"],
          ["matinecock-town-hall-confrontation-1969", "Princess Sun Tama and Matinecock supporters brought land claims and demands for recognition directly to Huntington officials in 1969.", "What changes when Native leaders speak for themselves inside a town government building?"],
          ["shinnecock-outpost-tax-demonstrations-1997", "Shinnecock people defended the Outpost during the 1997 conflict over New York taxation. The demonstrations made a practical question of sovereignty visible: which government has authority over commerce on Native land?", "Why are taxation disputes also disputes about jurisdiction?"],
          ["shinnecock-monument", "The Shinnecock Nation's 2019 monuments asserted authority to use tribal land for community revenue. The Nation's 2024 travel-plaza groundbreaking extended that work through a project it described as fully funded and managed by Shinnecock.", "How can an economic project also be an act of government?"]
        ]
      },
      {
        title: "Making a Living: Indigenous Work and Economic Development",
        slug: "making-a-living-economic-development",
        short_description: "Wampum, foodways, whaling, skilled labor, art, aquaculture, and sovereign enterprise.",
        long_intro: "This route follows how Native Long Islanders have supported families and communities through land and water knowledge, skilled work, trade, art, entrepreneurship, and tribally directed development. It also asks how dispossession narrowed choices, how workers negotiated unequal systems, and how economic sovereignty continues today.",
        theme: "economic-development",
        estimated_time_minutes: 30,
        recommended_grades: "Grades 7+",
        badge_name: "Making a Living Path Completed",
        key_questions: [
          "How did Native knowledge and skill shape Long Island's economy?",
          "How did dispossession change the choices available to Native families?",
          "What makes present-day economic development an expression of sovereignty?"
        ],
        sensitivity_level: "educational",
        sort_order: 2,
        stops: [
          ["fort-corchaug", "Corchaug artisans transformed local whelk and quahog shells into wampum used in diplomacy, ceremony, and exchange.", "How did shell-working knowledge create both economic and political power?"],
          ["mechowodt-treaty-reserved-rights-landscape-1639", "The 1639 agreement associated with Mechowodt reserved rights to plant, fish, hunt, and live across parts of the landscape.", "Why would reserved land-use rights matter as much as a boundary line?"],
          ["whaling", "Shinnecock, Unkechaug, Montaukett, and other Native whalemen brought maritime knowledge and specialized skill to shore-whaling crews while negotiating unequal labor systems.", "How can the same work show both expertise and exploitation?"],
          ["manor-of-st-george", "On May 23-24, 1676, Unkechaug leaders asked to whale with their own boats and sell what they produced where they chose.", "What did economic independence mean to Unkechaug leaders in 1676?"],
          ["eastville", "Eastville and nearby East End communities joined Native, Black, and mixed-heritage family networks connected to seafaring, domestic work, farming, factory labor, guiding, basketry, and woodcraft.", "How can work and kinship preserve community when official records divide people by race?"],
          ["shinnecock-hills-golf-club", "Shinnecock people helped build and maintain the golf course on dispossessed Shinnecock land, and Oscar Bunn competed in the 1896 U.S. Open.", "How did Shinnecock workers maintain a presence on land taken from the Nation?"],
          ["shinnecock-oyster-project", "The tribally managed Shinnecock Oyster Project joined shellfish restoration, technical training, jobs, and economic self-determination. Since 2019, the women-led Shinnecock Kelp Farmers have continued that relationship through aquaculture and climate response.", "How can aquaculture support both a living bay and a living community?"],
          ["mas-house", "Ma's House opened in 2021 as a Native-led art studio, residency, library, exhibition, and gathering space on the Shinnecock Reservation.", "What kinds of value does an artist-run space create beyond sales?"],
          ["shinnecock-monument", "The Shinnecock Nation built the Sunrise Highway monuments to create revenue under its own jurisdiction and broke ground nearby on a fully Shinnecock-funded and managed travel plaza in 2024.", "Who decides how tribal land can be used for economic development?"]
        ]
      },
      {
        title: "Whaling, Fishing, and the Coast",
        slug: "coastal-knowledge",
        short_description: "Coastal knowledge, whales, shellfish, fishing sites, and waterways.",
        long_intro: "This route follows shore, bay, whale, shellfish, and waterway sites that show the depth of Native coastal knowledge.",
        theme: "coast",
        estimated_time_minutes: 15,
        badge_name: "Coastal Knowledge Path Completed",
        key_questions: [
          "How did water shape foodways, travel, and community life?",
          "What does coastal knowledge include beyond fishing?",
          "How do present-day restoration projects continue older relationships with water?"
        ],
        sensitivity_level: "educational",
        sort_order: 3,
        stops: [
          ["whaling", "Whaling connects coastal knowledge, labor, ceremony, and Long Island maritime history.", "How can whaling history be told without reducing Native people to a single practice?"],
          ["whales-fin", "Whale's Fin keeps attention on a Shinnecock sacred place connected to whales and shore.", "Why do some places need careful public interpretation?"],
          ["jones-beach-drift-whale-rights", "Drift whale rights show how colonial records touched Native coastal authority.", "What does a legal record reveal about rights along the shore?"],
          ["shinnecock-oyster-project", "The Shinnecock Oyster Project shows contemporary shellfish restoration and stewardship.", "How does restoring shellfish also restore relationships with place?"],
          ["massapeoque-meadows-south-oyster-bay", "South Oyster Bay connects place names, marshes, and coastal food landscapes.", "How do wetlands hold history?"],
          ["seaford-creek-unqua-neck-cultural-landscape", "Creek and neck landscapes show how water routes shaped community geographies.", "How can a creek connect many kinds of history?"],
          ["napock-peconic-river-headwaters", "Napock centers ponds and wetlands near the Peconic River headwaters.", "Why do headwaters matter in coastal history?"]
        ]
      },
      {
        title: "Place Names and Language",
        slug: "place-names-language",
        short_description: "Indigenous place names, meanings, spelling variations, language roots, and colonial records.",
        long_intro: "This route follows Indigenous place names that preserve relationships among language, land, water, plants, and community memory.",
        theme: "language",
        estimated_time_minutes: 25,
        recommended_grades: "Grades 6+",
        badge_name: "Place Names Path Completed",
        key_questions: [
          "What can a place name remember?",
          "Why do spellings vary across colonial documents?",
          "How should we handle uncertainty when interpreting older names?"
        ],
        sensitivity_level: "general",
        sort_order: 4,
        stops: [
          ["appaquogue", "Appaquogue connects language with wetland plants and everyday materials.", "What does this name suggest about plant knowledge?"],
          ["werpos", "Werpos preserves a Brooklyn placename interpreted through landscape and vegetation.", "How does a placename keep local ecology visible?"],
          ["manchonack", "Manchonack connects Gardiners Island to an early land agreement and layered meanings.", "What changes when an island is read through its Indigenous name?"],
          ["nissaquogue", "Nissequogue shows how a river, town, and community name remain connected.", "How do names move between waterways and people?"],
          ["merrick-hempstead-plains", "Merrick connects the Hempstead Plains with community history and colonial-era references.", "What can a name tell us about a broad landscape?"],
          ["wamponamon-montauk-point", "Wamponamon carries Montauk Point history through an Indigenous placename.", "Why do eastern Long Island names matter to broader Native geography?"],
          ["shinnecock-ancestral-land", "Shinnecock connects people, homeland, bay, hills, plain, and community identity.", "How can one name gather many places?"],
          ["maspeth", "Maspeth links present-day Queens to Native placename history.", "How do Native place names remain inside urban geography?"],
          ["marechkawick", "Marechkawick is tied to early Brooklyn place naming and colonial documentation.", "How can public history keep older Native geographies visible?"],
          ["massapootupaug", "Massapootupaug centers water, bay, and place-name memory along the south shore.", "How do waterways shape language on the map?"]
        ]
      },
      {
        title: "Burial Grounds and Sacred Sites",
        slug: "burial-sacred-sites",
        short_description: "Protected places, with some locations shown broadly to prevent harm.",
        long_intro: "This respect path introduces protected and sensitive places with limited detail where privacy, care, or community safety requires it.",
        theme: "protected-knowledge",
        estimated_time_minutes: 18,
        recommended_grades: "Grades 8+",
        badge_name: "Respect Path Completed",
        key_questions: [
          "Why are some details intentionally limited?",
          "What does respectful learning require?",
          "How can public history protect burial grounds and sacred places?"
        ],
        sensitivity_level: "sensitive",
        sort_order: 5,
        stops: [
          ["indian-field-cemetery", "This stop asks visitors to approach cemetery history through memory, respect, and protection.", "What does it mean to learn without treating a place as a destination?", "Some details may be limited to protect burial grounds and community privacy."],
          ["council-rock", "Council Rock is connected to community memory and a sensitive landscape.", "How can a public marker point toward history without exposing too much?", "Some locations are shown broadly to prevent harm."],
          ["orient-burial", "Orient Burial is included as protected knowledge, with exact details limited.", "Why should some archaeological and burial details remain protected?", "Details are intentionally limited."],
          ["indian-island-site", "Indian Island requires careful interpretation because public access and sensitive history overlap.", "How can public parks carry responsibilities to Native ancestors?", "Learn with care and do not disturb protected places."],
          ["horse-barn", "Horse Barn Burial Site is treated with privacy and respect rather than visit-focused language.", "What is the difference between learning and locating?", "The public map should not encourage locating burial places."],
          ["fort-shinnecock", "Fort Shinnecock connects memory, defense, and sensitive Shinnecock land history.", "How can the map mark significance while respecting limits?", "Details may be limited to protect community privacy."]
        ]
      },
      {
        title: "Colonial Law and Land Loss",
        slug: "colonial-law-land-loss",
        short_description: "Deeds, petitions, town records, boundaries, legal conflicts, and dispossession.",
        long_intro: "This route follows places where colonial law, deeds, boundaries, and petitions reshaped Native land on Long Island.",
        theme: "law",
        estimated_time_minutes: 25,
        recommended_grades: "Grades 8+",
        badge_name: "Land Records Path Completed",
        key_questions: [
          "How did legal documents change Native land relationships?",
          "Who appears as a signer, witness, or translator?",
          "What is missing from colonial records?"
        ],
        sensitivity_level: "educational",
        sort_order: 6,
        stops: [
          ["mechowodt-treaty-reserved-rights-landscape-1639", "Mechowodt highlights treaty language, reserved rights, and the limits of colonial paperwork.", "What rights were Native leaders trying to preserve?"],
          ["hempstead-plains-deed-landscape-1643", "The Hempstead Plains deed landscape shows how broad territories were written into colonial claims.", "What happens when a living landscape becomes a deed description?"],
          ["mercock-land-dispute-1675", "The Mercock dispute connects land, testimony, and legal conflict.", "What does disagreement reveal about colonial land pressure?"],
          ["december-1685-deed-land", "The December 1685 deed centers a major Moriches-area land transaction.", "Who held authority in this agreement?"],
          ["jones-beach-drift-whale-rights", "Drift whale rights show legal attention to shoreline resources.", "How did colonial law try to define access to coastal life?"],
          ["manor-of-st-george", "The Manor of St. George connects estate power, colonial landholding, and Native labor history.", "How did manor systems reshape Native homelands?"],
          ["william-floyd-estate", "William Floyd Estate connects public history with Unkechaug labor and land context.", "What stories sit behind preserved colonial houses?"],
          ["merrick-road-ancient-south-shore-trail", "Merrick Road carries older Native route history through later colonial and modern infrastructure.", "How do roads preserve and overwrite older movement?"]
        ]
      },
      {
        title: "Plants, Animals, and Indigenous Ecology",
        slug: "plants-animals-ecology",
        short_description: "Species, habitats, seasonal knowledge, and Native ecological relationships.",
        long_intro: "This route follows wetlands, shellfish, plants, animals, ponds, and habitats that show Indigenous ecological relationships across Long Island.",
        theme: "ecology",
        estimated_time_minutes: 20,
        badge_name: "Ecology Path Completed",
        key_questions: [
          "How does Native history live in plants, animals, and habitats?",
          "What can wetlands and shellfish teach about stewardship?",
          "How do place names preserve ecological knowledge?"
        ],
        sensitivity_level: "educational",
        sort_order: 7,
        stops: [
          ["appaquogue", "Appaquogue links flags, wetland plants, and useful materials.", "How can plants become part of a place name?"],
          ["shinnecock-oyster-project", "The Shinnecock Oyster Project shows contemporary shellfish restoration.", "What does restoration repair beyond habitat?"],
          ["fresh-pond-site", "Fresh Pond connects shell middens, public learning, and coastal archaeology.", "How can public education protect vulnerable evidence?"],
          ["massapeoque-meadows-south-oyster-bay", "South Oyster Bay centers marshes, meadows, and shellfish landscapes.", "Why are marshes central to coastal life?"],
          ["lake-agawam", "Lake Agawam connects water, settlement, and Shinnecock geography.", "How does a lake shape local history?"],
          ["napock-peconic-river-headwaters", "Napock focuses attention on headwaters, ponds, and wetlands.", "Why begin coastal learning inland?"],
          ["poyhas-swamp", "Poyhas Swamp keeps wetland knowledge visible in a placename.", "How do swamps carry history?"],
          ["quarapin-round-swamp", "Quarapin links Round Swamp to older land and water memory.", "What does a swamp name preserve?"],
          ["whales-fin", "Whale's Fin connects animal life, ceremony, and Shinnecock shore memory.", "How can one coastal place hold more than one meaning?"]
        ]
      },
      {
        title: "Contemporary Native Long Island",
        slug: "contemporary-native-long-island",
        short_description: "Artists, cultural centers, present-day tribal nations, events, organizing, and Native futures.",
        long_intro: "This route follows present-day Native Long Island through community spaces, cultural centers, restoration, art, and public gathering.",
        theme: "contemporary",
        estimated_time_minutes: 15,
        badge_name: "Contemporary Native Long Island Path Completed",
        key_questions: [
          "Where is Native Long Island visible today?",
          "How do art, restoration, and gathering carry community futures?",
          "What does the map show when Native presence is not treated as past tense?"
        ],
        sensitivity_level: "general",
        sort_order: 8,
        stops: [
          ["shinnecock-indian-reservation", "The Shinnecock Indian Reservation is a present-day sovereign homeland.", "How does the map show Native nationhood now?"],
          ["unkechaug-indian-reservation", "Poospatuck is the Unkechaug Nation's reservation: the same families' home for centuries, and today.", "What does continuity look like on a map?"],
          ["mas-house", "Ma's House connects Native art, gathering, and community work.", "How can art create public memory and future possibility?"],
          ["shinnecock-nation-cultural-center-and-museum", "The cultural center is a public place for Shinnecock-led learning.", "Why does community authority matter in education?"],
          ["shinnecock-oyster-project", "The oyster project shows contemporary Native environmental stewardship.", "How does stewardship become public history?"],
          ["shinnecock-powwow-grounds", "The powwow grounds represent cultural gathering and annual public presence.", "What does gathering teach across generations?"],
          ["setalcott-powwow-grounds", "Setalcott Powwow Grounds connects public education, gathering, and present-day Native visibility.", "How do events help communities teach their own histories?"]
        ]
      }
    ];

// The first visit ever, to the site or to the app (Jeremy, 2026-12-24: "if their browser or their app has never been opened
// before, give them a first impression experience that's much more guided"): a welcome that offers the intro lesson above
// (shared-first-visit.js), until it has been answered once. Here is only whether it is due, asked before anything else of
// this visit is kept: a browser that holds something of ours has been here before. ?welcome=1 shows it at any time.
(function () {
  const KEY = "nli-first-visit";
  let due = false;
  try {
    const kept = window.localStorage, told = kept.getItem(KEY);
    due = told ? told === "due" : !Object.keys(kept).some(name => name.startsWith("nli"));
    if (!told) kept.setItem(KEY, due ? "due" : "done");
  } catch { /* Nothing can be kept: it would come at every visit. */ }
  const kit = () => window.NLI_MEDIA_UTILS.loadNamedScript("nli-first-visit-runtime", "NLI_FIRST_VISIT");
  window.NLI_INTRO = {
    slug: "start-here",
    first: due || /[?&]welcome=1\b/.test(window.location?.search || ""),
    // Shows it and answers with what was chosen: "lesson", "place", "about" or "map".
    async welcome(options) {
      const chosen = await (await kit()).open(options);
      try { window.localStorage.setItem(KEY, "done"); } catch {}
      return chosen;
    },
    // Where the lesson is, said beneath the button that leads to it. menu: that button's name, when it is not Learn itself.
    note: (button, menu = "") => void kit().then(made => made.note(button, menu)).catch(() => {}),
    back: () => Boolean(window.NLI_FIRST_VISIT?.back())
  };
})();
