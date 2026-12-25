// AR for the Android app's home-screen AR button and the AR button on a
// site panel: the camera opens straight onto bubbles (stories, people,
// words, finds) floating around the visitor. The AR view is a native (APK)
// screen. Photogrammetry scanning was removed on 2026-11-01.
(function () {
  function create(ctx) {
    const { state, DIRECTUS, openSheet, androidBridgeToken, requestUserLocation, nativeCachedUserPosition, sheetEl, listEl } = ctx;
    // The APK's offline shell passes iconBase (bundled "asset:" icons the AR
    // screen opens without a network) and siteDetail (the bundled page). The
    // APK keeps an identical copy of this file for offline use.

    // The AR button shows in any version of the app; one too old for AR
    // bubbles is asked to update.
    function arAppAvailable() {
      return Boolean(window.AndroidApp?.openArNearby || window.AndroidApp?.openScanSpace || iosAr());
    }

    // The iOS app's native AR screen (ARKit): it offers OnThisSiteIOSAR the way the
    // Android app offers AndroidApp.openArNearby. Stickers, the flag and placed photos
    // come later on iOS (canPlace).
    function iosAr() {
      return window.OnThisSiteIOSAR || null;
    }

    function arUserLocation() {
      const native = window.AndroidApp?.getCachedLocation ? nativeCachedUserPosition() : null;
      if (native) return { lat: native.latitude, lng: native.longitude };
      const known = Array.isArray(state.userLocation) ? state.userLocation : null;
      return known ? { lat: Number(known[1]), lng: Number(known[0]) } : null;
    }

    // AR like Pokémon GO: the camera opens straight away and bubbles float
    // around you at eye level, with no scan, marker card or placing needed.
    // Anywhere: teachings about the ancestral land you are standing on, the
    // biography people of the area (people of the past who ask you a word), and
    // nearby sites to visit. At a site (standing near it): what is unique to that
    // place. Burial grounds and sensitive places never become bubbles.
    const AR_ICON_BASE = ctx.iconBase || "https://nativelongisland.com/assets/map-icons/";
    const AR_PERSON_ICON = AR_ICON_BASE + "person-biography-marker.png";
    const AR_WORDS = 3;
    const AR_PEOPLE = 3;
    const AR_PEOPLE_KM = 20;
    // Around you, the ancestral land comes first: its own teachings (or, for a
    // land without them, its page's readings) and captioned photos, then the
    // Native place names nearby and the neighbouring homelands. Between mapped
    // lands, the nearest land within reach.
    const AR_LAND_READINGS = 4;
    const AR_LAND_PHOTOS = 2;
    const AR_PLACE_NAMES = 6;
    const AR_PLACE_NAME_KM = 8;
    const AR_NEIGHBOURS = 2;
    const AR_NEIGHBOUR_KM = 10;
    const AR_ISLAND_SLUG = "mattanwake-long-island";
    // Photo stories and plant IDs this close float where they were photographed.
    const AR_FIND_KM = 0.5;
    const AR_FINDS = 4;
    // Visitors' notes and photos listed on the "Visitor experiences" card.
    const AR_VISITS = 8;
    // Standing this close to a site (or inside its land) opens its own AR.
    const SITE_AR_KM = 0.5;

    // Short, complete teachings for the AR bubbles, written from each ancestral land's
    // reviewed page: three everyone sees first, then each territory's own. A bubble
    // shows the teaching; its source is small print at the bottom of the opened card.
    // Drafts and sources: research-workflow/ar-learnings-20261104/.
    const AR_LEARNINGS = {
      // Everyone sees these first, wherever they stand on Long Island.
      essentials: [
        { id: "homeland", title: "Every town on Long Island stands on Native homeland", text: "Long before English towns were founded in the 1600s, Algonquian-speaking communities lived across Long Island. Colonial deeds changed who held title to the land; they did not end Native people’s belonging to it.", more: "Each ancestral land in this app is broad homeland context, not an exact property or political boundary: Native life moved through villages, kinship, diplomacy, seasonal movement and shared land and water. Deeds recorded colonial claims; they did not record every family’s movements, relationships or continuing sense of belonging.", source: "On This Site land history, ancestral land entries" },
        { id: "still-here", title: "Native nations still live and govern on Long Island today", text: "The Shinnecock Indian Nation in Southampton and the Unkechaug Indian Nation in Mastic keep their own reservations and governments. Montaukett, Matinecock and Setalcott communities carry their histories forward too.", more: "Continuance is visible in work led by Native people: language renewal by Shinnecock, Unkechaug and Montaukett collaborators, the Setalcott Nation’s care for Conscience Bay, Matinecock descendants sharing their history at Flushing Town Hall, and Lenape Center’s art and education in New York.", source: "Shinnecock Indian Nation; National Park Service; Montauk Tribe of Indians; Flushing Town Hall (2018); Three Village Historical Society and Setalcott Nation (2025)" },
        { id: "memory", title: "A land acknowledgment means learning whose land you are on, and acting on it", text: "Acknowledging land is more than saying a name: learn whose homeland you stand in, listen to Native leaders, and respect the places and knowledge that communities choose to protect.", more: "The popular list of Long Island’s “thirteen tribes” is a later framework drawn from colonial records, not a full picture of Native government. A name missing from later records is not evidence that a people disappeared, which is why the bubbles here follow living communities as well as old documents.", source: "On This Site land history; John A. Strong, The Thirteen Tribes of Long Island: The History of a Myth" }
      ],
      lands: {
        "shinnecock-ancestral-land": [
          { id: "living-nation", title: "The Shinnecock have lived in Southampton since time immemorial", text: "Long before Southampton was founded in 1640, Shinnecock families fished, farmed and gathered around Shinnecock Bay and the Hills. Today the Shinnecock Indian Nation governs its own reservation on Shinnecock Neck.", more: "The Nation describes its people as belonging here since time immemorial and identifies community both on and off the reservation, with continuing ties to Westwoods. Shinnecock Bay, the Hills and Canoe Place connect that ancestral life with a living nation.", source: "Shinnecock Indian Nation, official website; On This Site, Shinnecock Ancestral Land" },
          { id: "recognition", title: "The Shinnecock Nation won federal recognition in 2010, 32 years after applying", text: "The Shinnecock first asked the U.S. government to formally acknowledge them as a tribe in 1978. After 32 years of review and a lawsuit, the Interior Department agreed in June 2010; it took effect on October 1, 2010.", more: "Federal recognition is the United States’ formal acknowledgment of a tribe as a sovereign nation, in a government-to-government relationship. The Nation had to prove seven criteria, among them that it had been identified as an Indian community since 1900, kept a distinct community and political leadership, and that members descend from the historical tribe. Recognition was a U.S. legal decision, not the beginning of a nation that was already here.", source: "Final Determination for Federal Acknowledgment of the Shinnecock Indian Nation, 75 Fed. Reg. 34760 (June 18, 2010); Bureau of Indian Affairs; Native American Rights Fund" },
          { id: "hills-1859", title: "An 1859 New York law took the Shinnecock Hills from the Nation", text: "Under a 1703 agreement, Southampton leased the Shinnecock Hills to the Nation for 1,000 years. In 1859 New York approved trading those rights, about 3,500 acres, for Shinnecock Neck; tribal members said the petition was forged.", more: "The Hills later became home to the Shinnecock Hills Golf Club, a college campus and summer houses. They remain a sacred burial landscape for the Nation. In 2005 the Nation sued to reclaim the land; the courts dismissed the claim as brought too late (a doctrine called laches), not because the history was disproven.", source: "Shinnecock Land Claim Historical and Legal Timeline; New York State law of March 16, 1859; On This Site, Shinnecock Hills" },
          { id: "wider-homeland", title: "The Shinnecock homeland is much bigger than today’s reservation", text: "The reservation is one living community within a wider homeland that includes Shinnecock Bay, Shinnecock Hills, Canoe Place and much of Southampton. Land loss shrank what the Nation holds, not where it belongs.", more: "Southampton’s older place names, coastal routes and gathering places preserve these relationships. Colonial land loss and later development reduced access to the homeland; they did not end Shinnecock belonging, which runs through leadership by Sachems and sunksquaws, maritime work, cultural life and modern sovereignty.", source: "On This Site, Shinnecock Ancestral Land" },
          { id: "circassian", title: "In 1876 ten men from Shinnecock died salvaging the wrecked ship Circassian", text: "The Circassian ran aground off Bridgehampton in December 1876. Shinnecock men hired to salvage its cargo stayed aboard, and when a second storm broke the ship apart on December 29, all ten of them died.", more: "Twenty-eight men died in all. The loss left nine widows and twenty-five fatherless children in the Shinnecock community. Shinnecock men had long worked the sea as whalers, fishermen and salvage crews, so the disaster reached nearly every family.", source: "Southampton History Museum, “Shipwreck: The Tragic Loss of the Circassian”; Bridgehampton Museum" },
          { id: "name", title: "“Shinnecock” has been read as “at the level land” or “at the big neck”", text: "A 1911 place-name study read Shinnecock as “at the level land or country”; linguist Ives Goddard later read it as “at the big neck.” Southampton’s 1640 records already speak of the “Shinecock plaine.”", more: "Recorded spellings include Shunnecock, Shinecock and Shinnacock. English use of the name spread from the plain across the hills, bay, canal and reservation. Both readings are attributed interpretations, not a settled translation, and colonial records document spelling and use; they do not define Shinnecock identity.", source: "William Wallace Tooker, Indian Place-Names on Long Island (1911), pp. 81–82; Ives Goddard, “A Note on Shinnecock in Munsee” (2017); Southampton Town Records, December 13, 1640" },
          { id: "bluefish", title: "Shinnecock elders recorded when the bluefish come into the bays", text: "A 2014 catalogue of Shinnecock elders’ knowledge follows bluefish from spring into late fall, when the bays become their feeding and breeding waters: knowledge built over generations of fishing.", more: "The same catalogue remembers blowfish caught in Shinnecock Bay, the Atlantic and around Mecox Bay, and smooth dogfish moving north in spring and south in autumn. Its attention to season and water conditions records knowledge built through repeated fishing.", source: "Shinnecock Environmental Department, Natural Resources Identified by Shinnecock Elders (2014), p. 2" },
          { id: "mussels", title: "Shinnecock elders left some mussels in place to hold the shore together", text: "Elders distinguished gathering from caring: blue mussels were preferred for eating, while ribbed “bank” mussels were often left alone because their beds held the shoreline together.", more: "Shells from both kinds of mussel were worn as jewelry. Crabbing is remembered as long-standing work along the water’s edge: blue-claw crabs, including their soft-shell stage, were food, while lady crabs usually were not eaten.", source: "Shinnecock Environmental Department, Natural Resources Identified by Shinnecock Elders (2014), p. 4" },
          { id: "oysters", title: "The Shinnecock Nation has run its own shellfish hatchery since 1980", text: "Oysters fed Shinnecock families, and their crushed shells enriched planting fields. In 1980 the Nation established a shellfish hatchery, which continues the work of growing oysters and clams.", more: "Fall scalloping is remembered as a much-anticipated part of Shinnecock food life, though elders noted poorer bay-scallop harvests in the years before 2014. Whelks gave food, shell ornaments and whistles.", source: "Shinnecock Environmental Department, Natural Resources Identified by Shinnecock Elders (2014), pp. 4–5" },
          { id: "wampum", title: "Wampum beads, cut from Long Island clam shells, were never just money", text: "White and purple wampum beads were made from the shells of hard clams (quahogs). Shinnecock elders describe them as carrying meaning in relationships of exchange, unlike the cash value colonists later gave them.", more: "Hard clams connected Shinnecock meals with tools, agriculture and wampum. Along the same shores, eelgrass served as weaving material and insulation for dwellings, and the elders’ catalogue notes restoration efforts underway in 2013.", source: "Shinnecock Environmental Department, Natural Resources Identified by Shinnecock Elders (2014), pp. 6–7" },
          { id: "language", title: "Shinnecock, Unkechaug and Montaukett people are bringing their language back", text: "Through the Algonquian Language Revitalization Project at Stony Brook University, Shinnecock people are relearning and teaching their Algonquian language with Unkechaug and Montaukett collaborators.", more: "The project works from historical word lists and community knowledge, and members of the nations as well as Stony Brook students are learning the languages. The shared work shows how distinct nations keep relationships across the lines on a map.", source: "Stony Brook University Department of Linguistics, Algonquian Language Revitalization Project" }
        ],
        "unkechaug-ancestral-land": [
          { id: "poospatuck", title: "The Unkechaug Nation still lives at Poospatuck in Mastic", text: "Unkechaug families live on the Poospatuck Reservation in Mastic, where Poospatuck Creek runs to the Forge River and Moriches Bay, the waters their ancestors fished for generations.", more: "The Unkechaug Indian Nation is recognized by New York State and governs its reservation community, with its own government, language work and relationships with land and water. The name connects Unkechaug people with Yaphank and Weeks Pond, Mastic-area places and South Shore waterways.", source: "National Park Service, Native American Heritage at Fire Island National Seashore; On This Site, Poospatuck Reservation (Unkechaug Nation)" },
          { id: "reservation-1700", title: "The Poospatuck Reservation began with a 1700 deed for 175 acres", text: "In 1700, William “Tangier” Smith, who held a vast estate on the South Shore, signed a deed setting aside 175 acres for the Unkechaug at Poospatuck. Over the centuries the reservation shrank to about 55 acres.", more: "The small area kept as a reservation is not the full extent of Unkechaug belonging, which reaches across Mastic, Moriches and Brookhaven’s waters. The wider homeland and the reservation are distinct but deeply connected parts of Unkechaug continuity.", source: "William Smith deed, July 2, 1700, as quoted on the Poospatuck Reservation historic marker (William G. Pomeroy Foundation); Mastic Peninsula Historical Society" },
          { id: "jefferson-1791", title: "Thomas Jefferson wrote down Unkechaug words at Poospatuck in 1791", text: "On a June 1791 trip to Long Island, Thomas Jefferson visited Poospatuck and recorded about 200 Unkechaug words, from animals and plants to numbers. His list survives at the Smithsonian and the American Philosophical Society.", more: "Jefferson believed the language was disappearing and took the Unkechaug women he met to be among its last speakers. More than two centuries later, his list is one of the sources Unkechaug people use to bring the language back.", source: "“Vocabulary of the Unquachog or Puspatuck” (1791), National Anthropological Archives, Smithsonian Institution; American Philosophical Society" },
          { id: "language", title: "Unkechaug people are teaching their language again", text: "Through the Algonquian Language Revitalization Project at Stony Brook University, Unkechaug people work with Shinnecock and Montaukett collaborators to relearn their language and teach it to the next generation.", more: "Continuance is visible in work led by Native people. Historical records such as Jefferson’s word list join community knowledge, and members of the nations as well as Stony Brook students are learning the languages.", source: "Stony Brook University Department of Linguistics, Algonquian Language Revitalization Project" },
          { id: "tobacus", title: "In 1693 Unkechaug Sachem Tobagus challenged Brookhaven’s claim to the beach", text: "In 1693 Sachem Tobagus (also written Tobacus) challenged Brookhaven’s claim to South Beach on Fire Island. English governors and William “Tangier” Smith used patents and estate law to claim the beach and bay anyway.", more: "Seventeenth-century Brookhaven records also name him in land transactions and boundary descriptions. Native relationships to the barrier beach continued through Unkechaug, Secatogue and Shinnecock stewardship.", source: "On This Site, Fire Island: Native Objections and English Estate Claims; John A. Strong, The Unkechaug Indians of Eastern Long Island: A History" },
          { id: "respect", title: "Some Unkechaug places are kept off maps on purpose", text: "Archaeological, ceremonial and family places around Poospatuck and Mastic are described only broadly, so they stay protected. Respect means following the Nation’s decisions about access and cultural knowledge.", more: "Historian John A. Strong’s work shows why the familiar “thirteen tribes” map should be handled carefully: the Unkechaug name appears in colonial records, while community life continued through land pressure, adaptation and survival.", source: "On This Site, Unkechaug Ancestral Land" }
        ],
        "montaukett-ancestral-land": [
          { id: "homeland", title: "Montauk takes its name from the Montaukett, who still call it home", text: "For thousands of years Montaukett families lived at Montauk and Indian Fields, fishing its waters and gathering along its shores. Montaukett people still live on the East End and keep their nation alive.", more: "Montaukett history connects language, fortified high land, shoreline movement, leadership, land loss and continued presence, from Montauk to Freetown and Eastville and as far as Wisconsin.", source: "Montauk Tribe of Indians; On This Site, Montaukett Ancestral Land" },
          { id: "hither-woods-1662", title: "After sheltering in East Hampton, the Montaukett kept rights in Hither Woods", text: "Narragansett raids in the 1650s drove many Montauketts to take refuge with East Hampton’s English settlers. Returning in 1661–62, they let the town claim Hither Woods but kept their houses, firewood and planted corn.", more: "The agreement, recorded February 11, 1661 (1662 by today’s calendar), shows how control of land changed hands without ending Native relationships to it, a pattern that runs through Montauk’s history until the 1879 sale.", source: "East Hampton Town Records, Copy Deed of 1661, pp. 206–208; John A. Strong, The Montaukett Indians of Eastern Long Island; East Hampton Town Trustees, History; On This Site, Hither Woods" },
          { id: "auction-1879", title: "In 1879 Montauk was auctioned off and Montaukett families were pushed out", text: "A court-ordered auction in 1879 sold more than 10,000 acres of Montauk to Brooklyn businessman Arthur Benson for $151,000. The sale was supposed to respect Montaukett rights, but Benson paid families to leave Indian Fields.", more: "Families were offered plots in Freetown, north of East Hampton, and their empty houses were torn down. When the Montauketts went to court to get their land back, the judge sided with Benson, leading to the 1910 ruling.", source: "Montauk Library Historic Archives; East Hampton Star, “Righting Centuries’ Wrongs” (November 21, 2024); On This Site, Montauk Auction Landscape (1879)" },
          { id: "1910", title: "In 1910 a New York judge wrongly declared the Montaukett “extinct”", text: "When Chief Wyandank Pharaoh sued to recover Montauk, Justice Abel Blackmar ruled in 1910 that the tribe no longer existed, pointing to intermarriage and stereotypes, while living Montauketts stood in his court.", more: "The ruling stripped away state recognition and helped make the loss of Montauk look legal, but it did not end Montaukett identity, kinship or political advocacy. Historians describe it as a racially motivated decision.", source: "Pharaoh v. Benson (N.Y. Sup. Ct. 1910); John A. Strong, The Montaukett Indians of Eastern Long Island" },
          { id: "recognition", title: "Montauketts are still fighting to restore their New York recognition", text: "Bills to restore Montaukett state recognition have passed New York’s legislature again and again, but governors have vetoed all eight since 2013. The latest veto was Governor Hochul’s, on December 18, 2026.", more: "The last bill, A10129, passed the Assembly on March 9, 2026 and the Senate 60–0 on May 12, 2026. It would take a new bill to try again. Recognition is a legal status, not proof that a people exists: Montaukett families and organizations have kept up community life, cultural education and advocacy the whole time.", source: "East Hampton Star, “Montaukett Recognition Vetoed Again” (December 25, 2025); East Hampton Press, “Eighth Montaukett Recognition Bill Vetoed by Governor” (December 19, 2026); New York State Senate, A10129 (2025–2026 session)" },
          { id: "brothertown", title: "Montaukett ancestors helped found the Brothertown Indian Nation", text: "In the late 1700s, Christian Montaukett, Pequot, Niantic and other coastal Native families united as Brothertown, settled among the Oneida in New York in 1784, and moved to Wisconsin in the 1830s.", more: "Mohegan minister Samson Occom was one of its founders. The Brothertown Indian Nation continues in Wisconsin today, so Montauk’s history reaches all the way to the Great Lakes.", source: "Wisconsin Historical Society; Brothertown Indian Nation" },
          { id: "pharoah-brothers", title: "Two Montaukett boys were indentured at Sylvester Manor in 1829", text: "In 1829 Montaukett brothers William and Isaac Pharoah, ages eight and five, were bound to work at Sylvester Manor on Shelter Island until age 21. William escaped in 1840 and sailed on a whaling voyage.", more: "Isaac completed his indenture and stayed at the Manor. Their story connects Montaukett families with Manhansett land on Shelter Island and with the whaling work that drew many Native men to sea.", source: "On This Site, Sylvester Manor; Sylvester Manor" },
          { id: "pharoah-1798", title: "In 1798 Sachem George Pharoah shared Montaukett words to be written down", text: "In 1798 George Pharoah, the 66-year-old Montaukett Sachem, repeated words of his language for John Lyon Gardiner, who wrote them down. That word list is one of the few records of the Montaukett language.", more: "Gardiner wrote that only about seven people could then speak the language, which was spoken with little difference across the East End. The Montaukett dialect was understood by Shinnecock, Unkechaug and New England peoples, and the list has since been published.", source: "Gaynell Stone, ed., Languages and Lore of the Long Island Indians, vol. IV" },
          { id: "2024", title: "In 2024 East Hampton honored the Montaukett Indian Nation", text: "In November 2024, for Native American History Month, East Hampton Town gave Chief Robert Pharaoh and Sandi Brewster-Walker a proclamation recognizing the Montaukett Indian Nation.", more: "The proclamation, read by Town Supervisor Kathee Burke-Gonzalez, recalled the 1910 ruling that had declared the tribe extinct. That year the Montauk Indian Museum stayed closed while the Montauk Historical Society reconsidered its exhibits under new federal NAGPRA rules on consulting tribes and returning ancestors.", source: "Christopher Walsh, “Town Recognizes the Montaukett Indian Nation,” East Hampton Star, November 14, 2024; Denis Hartnett, “Montauk Indian Museum Is in Flux,” East Hampton Star, August 1, 2024" }
        ],
        "corchaug-ancestral-land": [
          { id: "homeland", title: "The Corchaug lived on the North Fork long before Southold was founded", text: "Corchaug families farmed, fished and made wampum across the North Fork, roughly from Wading River toward Orient Point, long before English settlers founded Southold in 1640. Their name lives on in Cutchogue.", more: "That territory is an approximate description from nineteenth-century histories, not a rigid political boundary. Corchaug land use and kinship did not fit later town lines.", source: "John A. Strong, The Algonquian Peoples of Long Island from Earliest Times to 1700; On This Site, Corchaug Ancestral Land" },
          { id: "fort-corchaug", title: "Fort Corchaug in Cutchogue is a National Historic Landmark", text: "On Downs Creek in Cutchogue, the Corchaug built a palisaded fort in the 1600s. Archaeologists found shell, stone tools and finished wampum beads there, and it became a National Historic Landmark in 1999.", more: "The North Fork was one of the most important wampum-making regions in seventeenth-century America, and the beads and whelk shell suggest wampum was made in and around the fort’s walls. The site is protected within Downs Farm Preserve.", source: "National Park Service, National Register of Historic Places (1974) and National Historic Landmark (1999); Ralph Solecki, Archeological Position of Historic Fort Corchaug (1950); Cutchogue-New Suffolk Historical Council" },
          { id: "saugust", title: "After 1640 English settlers took over Corchaug fields at Saugust", text: "After English settlers founded Southold in 1640, newcomers took over cleared Corchaug fields at Saugust, a neck of land in the east of the town, while deeds, fences and grazing livestock narrowed Native access to land and the shore.", more: "Corchaug people did not simply disappear: individuals and families remained, moved among related Native communities and asserted their land rights.", source: "John A. Strong, The Algonquian Peoples of Long Island from Earliest Times to 1700; On This Site, Corchaug Ancestral Land and Saugust Neck" },
          { id: "robins-island", title: "A 1600s agreement kept Native fishing rights at Robins Island", text: "When Robins Island in Peconic Bay, known as Anchannock, passed to colonists between 1651 and 1665, the agreement still spelled out Native rights to fish and gather shells there.", more: "Rights written into colonial agreements show that land changing hands did not end Native use of the water, and that Corchaug and neighboring people negotiated to keep what mattered.", source: "On This Site, Anchannock / Robins Island" },
          { id: "1763", title: "In 1763 Corchaug people petitioned to defend their land at Indian Neck", text: "More than a century after Southold was founded, Corchaug people were still asserting their rights: a 1763 petition concerned land at Indian Neck and South Harbor.", more: "Reading colonial deeds alongside archaeology, family history and the 1763 petition keeps dispossession visible while recognizing Corchaug continuity, adaptation and legal resistance across generations.", source: "On This Site, Corchaug Ancestral Land" },
          { id: "descendants", title: "No Corchaug reservation remains, but that doesn’t mean no descendants", text: "There is no reservation bearing the Corchaug name today. That absence is not proof that Corchaug people left no descendants; families moved, married and found refuge among related Native communities.", more: "Particular family connections require family and community evidence; the map does not appoint another nation as a substitute for Corchaug identity.", source: "On This Site, Corchaug Ancestral Land" },
          { id: "diplomacy", title: "North Fork records show Corchaug diplomacy and wampum trade", text: "Seventeenth-century records name North Fork Native leaders such as Momoweta and Paucamp in dealings with the English town of Southold over diplomacy, trade and wampum.", more: "Corchaug history appears in land records, place-name sources, community memory and preservation discussions across the North Fork. Sensitive archaeological, burial and ceremonial places are not identified.", source: "On This Site, Corchaug Ancestral Land" }
        ],
        "manhansett-ancestral-land": [
          { id: "island", title: "Shelter Island’s Native name was Manhansack-Ahaquatuwamock", text: "Shelter Island is the homeland of the Manhansett, recorded in colonial papers as Manhansack-Ahaquatuwamock. Its waters connected Native communities long before a colonial plantation occupied the island.", more: "Early English records connect Manhansett people and leaders with Shelter Island and nearby Peconic waters through wampum, diplomacy, labor and land negotiations.", source: "On This Site, Manhansett Ancestral Land" },
          { id: "name", title: "“Manhansett” is read as “island land” or “neighborhood”", text: "The name Manhansett is read as “island land” or “neighborhood,” a fitting name for a people of an island in the Peconic bays. An older reading as a river mouth is rejected.", more: "Related forms include Manhansick and Manhansack-Ahaquatuwamock. The ending is understood as “at” or “about” rather than a river-mouth element.", source: "William Wallace Tooker, Indian Place-Names on Long Island (1911)" },
          { id: "montauk", title: "The Manhansett had close political and cultural ties with the Montaukett", text: "Researchers at the University of Massachusetts Boston describe the Manhansett as affiliated with the Montaukett, linked by political and cultural relationships across the East End.", more: "Historical affiliation does not by itself establish the descent of every present-day family, but it challenges the idea that each named community was isolated or vanished when its land passed into colonial hands.", source: "Fiske Center for Archaeological Research, University of Massachusetts Boston" },
          { id: "plantation", title: "In 1651 an English plantation took over Shelter Island", text: "In 1651 a provisioning plantation was established on Shelter Island, Manhansett land. Sylvester Manor’s own history says it was tied to Barbados sugar trade and depended on slavery and forced labor.", more: "The plantation transformed an inhabited homeland; it did not replace an empty landscape. Later, in 1829, two Montaukett boys were indentured there.", source: "Sylvester Manor; On This Site, Sylvester Manor" },
          { id: "wampum", title: "Manhansett workers made wampum at Sylvester Manor", text: "Archaeologists from the Fiske Center at UMass Boston found evidence of Native labor and wampum-making at Sylvester Manor: Manhansett people working on the plantation built on their own land.", more: "Wampum, diplomacy and labor appear together in the early records of Shelter Island, alongside the land negotiations that turned an Indigenous homeland into written boundaries.", source: "Fiske Center for Archaeological Research, University of Massachusetts Boston" },
          { id: "checkanoe", title: "Checkanoe said Shelter Island’s people never agreed to give up their homes", text: "After four Barbados sugar merchants bought a claim to all of Shelter Island in 1651, Checkanoe told colonial commissioners that the first English claimant had received only an area marked by trees, and that his people had never agreed to lose their homes.", more: "That first claimant was James Farrett, agent of the Earl of Stirling. A later declaration, dated March 1653 in today’s calendar, describes the Sachem Yokee handing over turf and a twig in an English possession ceremony and claims the Native inhabitants left. It records a colonial claim, not proof that everyone departed. Manhansett burial places are still kept off public maps so they stay protected.", source: "Jacob E. Mallmann, Historical Papers on Shelter Island and Its Presbyterian Church (1899); On This Site, Shelter Island Plantation Claim (1651–1652) and Manhansett Ancestral Land" }
        ],
        "setauket-ancestral-land": [
          { id: "nation", title: "Setauket is the homeland of the Setalcott Nation", text: "The town of Setauket carries the name of the Setalcott Nation, whose homeland around Setauket, Stony Brook and Port Jefferson reaches back thousands of years and continues through descendant families.", more: "Setauket and Setalcott homelands are remembered along North Shore necks, harbors, streams and inland routes as far as Wading River.", source: "Three Village Historical Society, Land Acknowledgment (October 2025), written in collaboration with the Setalcott Nation; William Stieglitz, “Conscience Bay watershed site opens with Setalcott Nation as stewards,” TBR News Media, May 2, 2025" },
          { id: "christian-avenue", title: "Christian Avenue in Setauket is a Black and Indigenous community", text: "Setalcott ties continue through descendant families, including the Black and Indigenous community along Christian Avenue in Setauket, now part of the Bethel–Christian Avenue–Laurel Hill Historic District.", more: "Preservation work there carries forward histories of Native, African American and mixed-heritage family life, labor, kinship and local cultural education.", source: "Three Village Historical Society, Land Acknowledgment (October 2025), written in collaboration with the Setalcott Nation; Long Island Historical Journal, “The Bethel Christian Avenue Laurel Hill Historic District”" },
          { id: "last-member", title: "The Setalcott reject old stories that their nation died out", text: "Writers long declared Long Island’s Native peoples gone, labeling someone “the last” of a nation. The Three Village Historical Society’s 2025 land acknowledgment, written with the Setalcott Nation, rejects those extinction stories.", more: "The acknowledgment supports Setalcott sovereignty and commits the society to sharing stewardship of Native archaeological collections and to caring for and protecting cemeteries with the Nation.", source: "Three Village Historical Society, Land Acknowledgment (October 2025), written in collaboration with the Setalcott Nation" },
          { id: "waters", title: "The Setalcott Nation now cares for a restored wetland at Conscience Bay", text: "In April 2025 New York reopened the Conscience Bay–Little Bay tidal wetland with the Setalcott Nation as its stewards. Volunteers planted black oak, red maple and white cedar, and the Nation plans kelp farming near Poquott.", more: "Kelp farming in Setauket Harbor helps reduce nitrogen pollution. At the opening, co-chair Helen “Hart of the Morning Star” Sells said she was happy the land had been returned home, and youth committee chair A’riel Hart spoke about preserving the land together.", source: "William Stieglitz, “Conscience Bay watershed site opens with Setalcott Nation as stewards,” TBR News Media, May 2, 2025" },
          { id: "council", title: "Helen Sells and Robert Thompson co-chair the Setalcott Native American Council", text: "Helen “Hart of the Morning Star” Sells and Robert “Silver Wolf” Thompson are co-chairs of the Setalcott Native American Council, honored in the 2025 land acknowledgment the Nation wrote with the Three Village Historical Society.", more: "The acknowledgment also honors Setalcott elders and leaders across generations, among them Gail “Chief Running Water” Revis and Chief Theodore “Blue Medicine” Green (1927–2007), a historian and former trustee of the society.", source: "Three Village Historical Society, Land Acknowledgment (October 2025), written in collaboration with the Setalcott Nation" },
          { id: "warawakmy", title: "In 1655 the Setauket Sachem Warawakmy signed the Setauket deed", text: "On April 14, 1655, a deed for Setauket land was signed by Warawakmy, named as a Setauket Sachem. Deeds like it recorded colonial claims but left out much of Native law, kinship and understanding of land.", more: "Wyandanch is not named in that deed. Records around Warawakmy point to people negotiating, surviving and keeping a presence in a changing Brookhaven landscape.", source: "Brookhaven Town Records" },
          { id: "name", title: "“Setauket” is read as “land at the mouth of a river”", text: "Setauket has been interpreted as “land at the mouth of a river or creek,” an early twentieth-century reading rather than a final community translation. Records spell it Setalcott, Seatauke, Setokett and more.", more: "Recorded forms also include Sichteyhacky, Setawke and Selasacott. At Stony Brook, members of the nations as well as students are learning the languages.", source: "William Wallace Tooker, Indian Place-Names on Long Island (1911); Stony Brook University Department of Linguistics" }
        ],
        "nissaquogues": [
          { id: "river", title: "The Nissequogue River carries the name of the people who lived along it", text: "Generations of Nissequogue people lived along this river, its shores and nearby North Shore places such as Smithtown and Stony Brook. The river’s name is one of the clearest traces of that homeland.", more: "The river is more than a surviving word: it connects the older Nissequogue homeland with the shores and settlements recorded later.", source: "On This Site, Nissequogue Ancestral Land" },
          { id: "neighbours", title: "Matinecock and Setalcott neighbors still live on this North Shore", text: "The Matinecock to the west and the Setalcott to the east remain present today. Their family histories reach beyond the separate territories drawn on maps, including the Nissequogue homeland between them.", more: "Their public accounts describe descendant families, cultural responsibilities and relationships that do not fit neatly inside the familiar “thirteen tribes” map.", source: "Flushing Town Hall (2018); Three Village Historical Society and Setalcott Nation (2025)" },
          { id: "smithtown", title: "Nissequogue people challenged Richard Smith’s claim to their land", text: "After a 1659 deed, Nissequogue people disputed Richard Smith’s claim to the river valley, and leaders such as Nesatesconsett pressed claims of their own. Later agreements recorded payments and rights they kept.", more: "Colonial patents then strengthened Smith’s claim into an inheritable estate and required English settlement: the path by which Smithtown took shape on Nissequogue land.", source: "Records of the Town of Smithtown, Long Island, N.Y. (1898), pp. 3–5, 8–9, 16–17; On This Site, Smithtown: Contested Land and Native Rights" },
          { id: "extinct", title: "A tribal name missing from later records doesn’t mean a people vanished", text: "Later records often stopped using the Nissequogue name. A missing label in colonial paperwork is not a sound basis for declaring a people extinct; families moved, married and lived on.", more: "Later boundary disputes and place-name studies keep the Nissequogue River and nearby villages visible as Native geography within a modern North Shore landscape.", source: "On This Site, Nissequogue Ancestral Land" }
        ],
        "secatogue-ancestral-land": [
          { id: "bay", title: "The Secatogue lived along the creeks and marshes of Great South Bay", text: "Secatogue people lived along the creeks, meadows and shores of Great South Bay, around today’s Islip and Bay Shore, long before colonial towns were founded there.", more: "Secatogue history is tied to South Shore tidal creeks, bay travel, colonial deed records, community gatherings and later descendant history.", source: "National Park Service, Native American Heritage at Fire Island National Seashore; On This Site, Secatogue Ancestral Land" },
          { id: "fire-island", title: "The Secatogue are among Fire Island’s first peoples", text: "The National Park Service counts Secatogue people among the ancestral communities of the Great South Bay and Fire Island, whose shores and marshes were part of their homeland.", more: "The historical records connect the Secatogue name to shore, creek and meadow places and to relationships with neighboring Native leaders.", source: "National Park Service, Native American Heritage at Fire Island National Seashore" },
          { id: "name", title: "Dutch records called Secatogue land Sichetanyhacky", text: "In Dutch-period records, Sichetanyhacky (also Siketenhacky) names the country of the Secatogue, at the eastern edge of Massapequa land on the South Shore.", more: "Colonial spellings like these were written by Dutch and English record keepers; they are evidence of a Native place and people, not a single standardized name.", source: "Documents Relative to the Colonial History of the State of New York, vol. XIV; William Wallace Tooker, Indian Place-Names on Long Island (1911)" },
          { id: "islip-1683", title: "A 1683 agreement in Islip kept Native rights to live, plant and fish", text: "When William Nicoll made a 1683 agreement with Winnaquaheagh for land in Islip, it kept Native rights to live, plant and fish on the land he had not developed, and Native residents stayed.", more: "English patents later strengthened private estate claims. Islip’s separate estates show why a deed, a colonial patent and a town are different steps in the history of land loss.", source: "Winnaquaheagh–William Nicoll agreement, November 29, 1683; On This Site, Islip: Colonial Estates and Continuing Native Rights" },
          { id: "captree-1814", title: "In 1814 a court rejected rival colonial claims to Captree Island", text: "Secatogue people are named in a 1705 beach deed. When two colonial parties later fought over Captree, Oak and Grass islands in Great South Bay, an 1814 decree rejected both of their titles.", more: "Later town agreements over the islands did not amount to new Native consent: the original Native relationship to these bay islands was never simply handed over.", source: "On This Site, Captree and the Bay Islands: Native Agreements and Competing Claims" },
          { id: "living-coast", title: "Unkechaug and Shinnecock neighbors show the South Shore never emptied", text: "The Unkechaug community at Poospatuck and the Shinnecock Nation keep Native life visible along this coast, so the story of a vanished Native South Shore does not hold.", more: "Their presence does not establish that every Secatogue family became part of either nation; it does show Native continuance across the wider coastal region.", source: "National Park Service; Shinnecock Indian Nation" }
        ],
        "massapequa-ancestral-lands": [
          { id: "fort-massapeag", title: "Fort Massapeag in Massapequa is a National Historic Landmark", text: "At Fort Neck on South Oyster Bay, a deed of July 13, 1696 already referred to an old fort. Archaeologists later read Fort Massapeag as a place of Native–Dutch trade, possibly of wampum-making, and in 1993 it became a National Historic Landmark.", more: "An older story ties the fort to a 1653 attack led by John Underhill, but the Town of Oyster Bay notes that this tradition is disputed. In April 2026 the town unveiled a new interpretive sign on Fairfax Road. The Massapequa name belongs to both this South Shore place and its people.", source: "Atlas of Mutual Heritage, Massapeage, fort (Oyster Bay); Town of Oyster Bay, A Guide to Historic Places (2025); On This Site, Fort Massapeag" },
          { id: "tackapousha", title: "In 1656 Sachem Tackapousha made peace with the Dutch for the Massapequa", text: "In March 1656 Tackapousha, Sachem of the Massapequa, represented his people in a peace agreement with Peter Stuyvesant, director-general of New Netherland, as Dutch and English settlers pressed into South Shore fields, meadows and waterways.", more: "Massapequa history includes agreements, deeds, diplomacy, fortification and disputed colonial authority around South Oyster Bay and Fort Neck. These records show land loss as a contested process involving Native leadership.", source: "Atlas of Mutual Heritage, Massapeage, fort (Oyster Bay); John A. Strong, The Algonquian Peoples of Long Island from Earliest Times to 1700" },
          { id: "1639", title: "A 1639 deed preserves the names of Massapequa people", text: "The 1639 Marossepinck deed names Mechowodt, Piscamoc and others, and a 1656 treaty names Tackapousha with allied western Long Island leaders: real people behind the place names.", more: "The 1639 deed also names Wattewochkeouw, Kachpoher and Ketchquawars, and the 1658 Massapeoque Meadows record preserves Massapequa, Rockaway and Secatogue names together.", source: "Documents Relative to the Colonial History of the State of New York, vol. XIV; John A. Strong" },
          { id: "name", title: "“Massapequa” is read as “great water land”", text: "Massapeague is interpreted as “great water land” or “land on the great cove,” fitting a homeland centered on South Oyster Bay. Colonial records spell it dozens of ways.", more: "Related forms include Marsapeague, Masepeage, Marossepinck and Massepinc. Necochawodt is a personal name rather than a confirmed place name.", source: "William Wallace Tooker, Indian Place-Names on Long Island (1911)" },
          { id: "meadows", title: "Massapequa’s tidal meadows were both a home and a contested resource", text: "The salt meadows and tidal waters of South Oyster Bay fed Native life around Massapequa. Colonists later claimed those same meadows, and the records of their disputes preserve the names of the Native people involved.", more: "The 1658 Massapeoque Meadows record names Massapequa, Rockaway and Secatogue people together, a sign of how wetlands could be both a home landscape and a resource fought over.", source: "On This Site, Massapeoque Meadows / South Oyster Bay; An Illustrated History of Massapequa" },
          { id: "villages", title: "Long Island had villages, not thirteen neat tribes", text: "The popular list of Long Island’s “thirteen tribes” makes Native life look like fixed townships. Life was organized through villages, kinship, diplomacy, seasonal movement and shared land and water.", more: "Massapequa remains a homeland name with continuing community memory, best understood as a guide to people and place rather than a claim that every modern line marks an old political border.", source: "John A. Strong, The Thirteen Tribes of Long Island: The History of a Myth" }
        ],
        "matinecock-traditional-land": [
          { id: "homeland", title: "The Matinecock homeland stretches from Queens across the North Shore", text: "Matinecock ancestral land reaches from northeastern Queens across Long Island’s North Shore, through Oyster Bay, Glen Cove, Cold Spring Harbor and Huntington. Matinecock families still live here.", more: "Colonial deeds and place-name spellings record land pressure, while later sources and public memory show continued Native presence through descendant families and cultural work.", source: "Flushing Town Hall (2018); On This Site, Matinecock Traditional Land" },
          { id: "1931", title: "In 1931 Matinecock graves were moved to widen Northern Boulevard", text: "When Northern Boulevard in Little Neck was widened in 1931, about 30 Matinecock ancestors were moved from their burial ground to the churchyard of Zion Episcopal Church in Douglaston, a loss descendants describe as devastating.", more: "The marker over them, a split boulder, calls them “the last of the Matinecoc,” yet descendants still live nearby: family historian Donna Gentle Spirit Barron makes her home in Little Neck. In 2018 the burial site was restored and rededicated with Matinecock people, and in 2015 the corner of Northern Boulevard and Marathon Parkway was co-named Matinecock Way.", source: "Queens Chronicle (QNS), “Little Neck teen to restore Matinecock Indian burial site” (August 24, 2018) and “Flushing-born Native American keeps her family heritage alive” (July 2018); Zion Episcopal Church, Douglaston; On This Site, Matinecock Way" },
          { id: "1969", title: "In 1969 Matinecock leaders confronted Huntington over their land", text: "In 1969 Princess Sun Tama (Ann Harding Murdock) and the Matinecock Indian Council confronted Huntington officials, challenging the town’s reliance on colonial deeds to claim Matinecock land.", more: "They insisted that Matinecock title, memory and political identity did not depend on whether officials acknowledged them. Recognition by outsiders, ownership in deeds and Native belonging are different matters.", source: "On This Site, Matinecock Town Hall Confrontation (1969)" },
          { id: "huntington-1653", title: "Huntington’s 1653 “First Purchase” came with conditions", text: "On April 2, 1653, Raseokan and other Native signers made an agreement with three Englishmen for land from Cold Spring Harbor toward Northport Harbor. It required the bounds to be shown within twenty days, or it was void.", more: "Its boundary language and conditions matter as much as the word “purchase.” It was one step in a longer expansion toward the South Shore, as later acquisitions and patents turned Matinecock homeland into town-held and private property.", source: "Town of Huntington Archives, The First Purchase (April 2, 1653), transcription by Town Archivist Antonia S. Mattheou" },
          { id: "flushing", title: "Flushing’s settlers had to respect Native gathering rights", text: "In 1645 Willem Kieft, director of the Dutch colony of New Netherland, authorized Flushing’s settlers. A later agreement with named Native proprietors covered the land they occupied but kept Native rights to gather there.", more: "Agreements like this show that colonial towns in present-day Queens grew over Native land in steps, and that Native people negotiated to keep using it.", source: "Henry D. Waller, History of the Town of Flushing (1899); On This Site, Flushing: A Charter Before a Native Land Agreement" },
          { id: "2018", title: "In 2018 Matinecock descendants told their own history at Flushing Town Hall", text: "On July 26, 2018, Flushing Town Hall hosted “Honoring the First People of Queens,” a panel where Matinecock descendants shared their history and customs in their own voices.", more: "Panelists included family historian Donna Gentle Spirit Barron, author of five books about her Matinecock ancestors of Little Neck, and artist Tecumseh Ceaser, a descendant of chiefs of both the Matinecock and Montaukett.", source: "Queens Chronicle (QNS), “Flushing-born Native American keeps her family heritage alive” (July 2018); Flushing Town Hall" },
          { id: "name", title: "“Matinecock” may mean “at the place of observation”", text: "Matinecock is interpreted as “at the place of observation,” “at the place to look around from” or “at the hilly land,” fitting the North Shore’s hills and harbors.", more: "Recorded forms include Matinnekonck, Martinnehouch, Matinnecoke, Montinnecok and Metinicok.", source: "William Wallace Tooker, Indian Place-Names on Long Island (1911)" }
        ],
        "merrick-ancestral-land": [
          { id: "homeland", title: "Merrick is named for the Merikoke people of the South Shore plains", text: "Today’s Merrick recalls the Merikoke homeland of open plains, creeks and South Shore bays in what is now Nassau County. Native people still gather and assert belonging on this coast.", more: "Merrick/Merikoke history overlaps with Massapequa, Rockaway, Canarsie, Secatogue and Matinecock histories. The name keeps people visible where modern maps often remember only roads and property lines.", source: "On This Site, Merrick Ancestral Land" },
          { id: "1675", title: "In 1675 Sachem Tackapousha said Hempstead never paid for Merrick land", text: "At a hearing on August 5, 1675, Tackapousha and other Native speakers told colonial officials that Hempstead had never paid for Mercock (Merrick) land, challenging the town’s evidence.", more: "They also challenged another Sachem’s authority to give the land away. A 1657 Hempstead confirmation already bore the marks of Takaposha, Wantagh, Chegonoe and others.", source: "On This Site, 1675 Mercock Land Dispute; John A. Strong, The Algonquian Peoples of Long Island from Earliest Times to 1700" },
          { id: "contested", title: "Hempstead’s 1643 land deal was disputed, not a simple sale", text: "In 1643 Native representatives of Massapequa, Merrick and Rockaway communities made a land transaction with English purchasers Robert Fordham and John Carman, but its meaning was argued over for decades.", more: "Such papers record diplomacy, translation, boundary disputes and Native legal resistance, not just sales, during the years colonial governments turned Native homelands into English town land.", source: "On This Site, Merrick Ancestral Land" },
          { id: "name", title: "“Merrick” is read as “bare land,” the open Hempstead Plains", text: "Merrick is connected with an Algonquian meaning of bare land or plain, fitting the Hempstead Plains, once a vast open grassland.", more: "Recorded forms include Merriack, Meracock, Moroke, Mericoke, Mercock and Meroke. Written down by English and Dutch record keepers, they are historical evidence rather than one final spelling.", source: "William Wallace Tooker, Indian Place-Names on Long Island (1911)" },
          { id: "2023", title: "In 2023 Native paddlers gathered by canoe at Jones Beach", text: "A 2023 Native canoe gathering at Jones Beach connected this South Shore with Native people who continue to travel its waters and assert their belonging here.", more: "The Wantagh High School mascot debate and the canoe gathering connect this region with present-day questions of Indigenous representation and sovereignty. The Montaukett Nation’s 2022 Hempstead Lake invitation documents public outreach too.", source: "The Long Island Advocate (2023)" },
          { id: "learning", title: "Markers and preserves near Merrick teach its Native history", text: "The Lister Park Greenway marker introduces Native histories of the Mill River, and Hempstead Plains Preserve links prairie conservation with the history of land once held in common.", more: "Meroke Preserve carries a regional name along Newbridge Creek, and the Duke’s Laws roadside marker connects a Hempstead street corner with colonial restrictions on Native land, trade and worship.", source: "On This Site, Merrick Ancestral Land" }
        ],
        "rockaway-traditional-land": [
          { id: "lenape", title: "Rockaway is part of the Lenape homeland", text: "Rockaway preserves a Native name on the shores of a much older Lenape homeland, where Jamaica Bay, islands and waterways connected people long before colonial deeds divided the land.", more: "Rockaway history spans western Long Island, Jamaica Bay, Hempstead Bay and the South Shore islands, and overlaps with Merrick, Massapequa and Canarsie through diplomacy, trade and kinship.", source: "National Park Service" },
          { id: "continue", title: "Lenape people live on, in New York and far beyond", text: "Displacement did not end Lenape life: Lenape communities continue in their homeland and in nations beyond New York, many of them far from the coast their ancestors knew.", more: "Lenape Center describes a people whose present-day nations and cultural work extend across a diaspora as well as the ancestral homeland. Being forced from land can separate a community from it without ending its relationship to it.", source: "Lenape Center" },
          { id: "1655", title: "A 1655 deed preserves the names of Rockaway leaders", text: "The 1655 Rockaway Neck deed names Ruckquaheag, Ronnessoke and Adam, also called Achitteronose, among others: people of Rockaway recorded in the colonial paperwork.", more: "Earlier records include a 1639 western Long Island deed boundary reaching from Rockaway and the 1643 Hempstead deed linking Rockaway with Massapequa and Merrick communities.", source: "Documents Relative to the Colonial History of the State of New York, vol. XIV; John A. Strong" },
          { id: "palmer-1685", title: "In 1685 an English patent claimed Rockaway’s Native coastal homeland", text: "In 1685 John Palmer took a deed for Rockaway and English Governor Thomas Dongan granted him a patent. The town of Hempstead disputed it, and Palmer later passed the land to Richard Cornell.", more: "Following the named parties shows how colonial title passed between settlers. Colonial title is not the same as Native disappearance: Rockaway was a Native homeland before the patent and its people’s relationships continued after it.", source: "On This Site, Rockaway: Native Homeland, English Patent and Private Transfers" },
          { id: "1657", title: "In 1657 Rockaway’s Sachem met other Long Island leaders at Hempstead", text: "At a 1657 conference in Hempstead, Mangwobe of Rockaway met with Tackapousha of Massapequa, Wyandanch of Montauk, the interpreter Cockenoe and Merrick representatives.", more: "Meetings like this show Long Island’s Native leaders acting together in diplomacy. Village and archaeological references are kept broad so sensitive places are not mapped for visitation.", source: "Documents Relative to the Colonial History of the State of New York, vol. XIV" }
        ],
        "canarsie-traditional-land": [
          { id: "homeland", title: "Canarsie was a Native community in what is now Brooklyn", text: "Canarsie, also written Canarsee, carries the name of a Native community whose homeland included parts of present-day Brooklyn and Jamaica Bay. Generations lived from and cared for these shores.", more: "The name connects the modern neighborhood to the older Native geography of Brooklyn and Jamaica Bay, before Dutch and English settlement brought dispossession.", source: "National Park Service; On This Site, Canarsie Traditional Land" },
          { id: "gowanus-1636", title: "Gowanus in Brooklyn was Canarsee farmland before a 1636 purchase", text: "In 1636 colonists made a purchase at Gowanus, a Brooklyn landscape already cultivated by Canarsee people. Dutch records wrote the creek and bay as Gowanus, Gowanes and Gouwanes.", more: "The fields colonists wanted were already planted: purchases like this one took over working Native farmland, not empty ground.", source: "Alyssa Loorya, Eileen Kao and Elissa Rutigliano, Phase IA Documentary Study (2021, revised 2024); On This Site, Gowanus" },
          { id: "bushwick-1638", title: "In 1638 the Dutch claimed Native land along Brooklyn’s East River shore", text: "A 1638 agreement with named Native leaders gave the Dutch West India Company a claim along the East River. Company grants and later towns took over a homeland now within Greenpoint and Williamsburg.", more: "Brooklyn’s Native fields and shorelines became colonial claims through separate agreements, expanding settlement and war, one place at a time.", source: "Documents Relative to the Colonial History of the State of New York, vol. XIV; On This Site, East River Company Claim / Early Bushwick (1638)" },
          { id: "nayack-1652", title: "A 1652 agreement required Native families to leave Nayack in Brooklyn", text: "In 1652 an agreement for Nayack, in today’s southern Brooklyn, explicitly required its Native residents and their descendants to leave: one of the clearest records of removal on western Long Island.", more: "Removal did not end Lenape life: Lenape people continue in their homeland and beyond it, and cultural return to New York continues today.", source: "Documents Relative to the Colonial History of the State of New York, vol. XIV; On This Site, Brooklyn: Native Fields, Colonial Claims and Forced Removal" },
          { id: "lenape-center", title: "Lenape people run Lenape Center in Manhattan to tell their own history", text: "Lenape Center in Manhattan was founded by Lenape people, among them Joe Baker and Curtis Zunigha, enrolled members of the Delaware Tribe of Indians. Through art, language and public history it connects today’s Lenape nations with their homeland in New York.", more: "That shared continuance is not the same as a documented family line for every Canarsie family; the surviving records are too thin to trace each one.", source: "Lenape Center, About Us; On This Site, Canarsie Traditional Land" },
          { id: "mohawk-story", title: "Historians doubt the old story that the Mohawk destroyed the Canarsie", text: "Later writers repeated a dramatic story that the Canarsie of Flatlands, in Brooklyn, were conquered or wiped out by the Mohawk. Modern scholarship treats it as a tradition that slipped into popular history, not proof that Canarsie community life ended.", more: "Seventeenth-century Dutch and English grants, petitions and patents still name Canarsie people on the land as it became colonial property. Displacement and changed community names do not amount to disappearance; Lenape people continue in their homeland and beyond it.", source: "John A. Strong, Long Island Historical Journal 14, nos. 1–2 (2001); On This Site, Canarsie" }
        ]
      }
    };

    // New York City: inside the five boroughs these three essentials replace the Long Island ones, and
    // the city's own "Did you know?" teachings follow, places within AR_NYC_NEAR_KM first. Off a mapped
    // ancestral land (Manhattan, the Bronx, Staten Island) the pin says Lenapehoking. Drafts and sources:
    // research-workflow/manhattan-nyc-20261128/.
    const AR_NYC_NEAR_KM = 2;
    const AR_NYC = {
      // The city's boundary, simplified (OpenStreetMap relation 175905).
      boundary: { type: "MultiPolygon", coordinates: [[[[-74.2581,40.5087],[-74.253,40.4867],[-74.2253,40.4766],[-73.9779,40.5191],[-73.9021,40.4921],[-73.8935,40.505],[-73.8126,40.53],[-73.7836,40.5364],[-73.7572,40.5312],[-73.7565,40.5862],[-73.7376,40.5935],[-73.7381,40.6026],[-73.7455,40.6119],[-73.7665,40.6149],[-73.7671,40.624],[-73.7394,40.6353],[-73.7411,40.6473],[-73.7248,40.6523],[-73.7303,40.7222],[-73.708,40.7278],[-73.7002,40.7393],[-73.7016,40.7525],[-73.7503,40.7825],[-73.7797,40.8121],[-73.7804,40.8264],[-73.7584,40.8453],[-73.7484,40.8718],[-73.8243,40.8891],[-73.8511,40.9101],[-73.8593,40.9005],[-73.9183,40.9176],[-73.9636,40.8266],[-74.014,40.7576],[-74.0264,40.7001],[-74.0558,40.6515],[-74.087,40.6515],[-74.126,40.6422],[-74.1817,40.6465],[-74.1914,40.642],[-74.2024,40.6316],[-74.2048,40.6061],[-74.1996,40.5978],[-74.2146,40.5605],[-74.2314,40.5592],[-74.2475,40.5494],[-74.246,40.521],[-74.2581,40.5087]]],[[[-74.0439,40.6902],[-74.0463,40.6893],[-74.0436,40.6888],[-74.0439,40.6902]]],[[[-74.0389,40.6997],[-74.0399,40.6986],[-74.0384,40.6987],[-74.0389,40.6997]]]] },
      here: {
        title: "You are in Lenapehoking, the Lenape homeland",
        land: "New York City · Lenapehoking",
        caption: "New York City lies in Lenapehoking, the homeland of the Lenape. Lenape people lived around the harbor, its islands and its rivers when European ships arrived.",
        more: "Settlers, and later the United States, pushed Lenape people west onto reservations in Oklahoma, Wisconsin and Ontario. Lenape nations live there today, and Lenape people come back to New York to teach their own history.",
        credit: "Native News Online (2022); On This Site, Manhattan"
      },
      essentials: [
        { id: "lenapehoking", title: "New York City stands in Lenapehoking, the Lenape homeland", text: "Lenape communities lived around the harbor, its islands and its rivers long before the Dutch arrived. Manhattan’s own name comes from Munsee, the Lenape language.", more: "Settlers, and later the United States, pushed Lenape people west onto reservations in Oklahoma, Wisconsin and Ontario, where Lenape nations live today. Lenape people come back to New York to teach their own history: the Lenape Center, founded in 2008, works to continue Lenapehoking in the city.", source: "Jenna Kunze, Native News Online (2022); Joe Baker and Hadrien Coumans, Urban Omnibus (2020); Robert Juet’s journal (1609); On This Site, Manhattan" },
        { id: "urban-native", title: "New York has one of the largest urban Native communities in the country", text: "The 2020 Census counted 180,866 New Yorkers who are American Indian or Alaska Native, alone or with another race: about 2 percent of the city. Queens has the most, then Brooklyn, the Bronx, Manhattan and Staten Island.", more: "Sutton King (Menominee and Oneida), president of the Urban Indigenous Collective, puts the city’s Indigenous community at more than 181,000, including Taíno people and Indigenous peoples of Mexico and the global south. She says people are often surprised to hear it.", source: "U.S. Census Bureau, 2020 Census (table P6); Lynn Brown, BBC Travel (2024)" },
        { id: "every-day", title: "You are on Native land every day of the year, not only in November", text: "Liana Shewey (Mvskoke), co-owner of Relative Arts in the East Village, asks New Yorkers to support Native people and keep them visible all year round.", more: "Learn whose land you stand on, listen to Lenape and other Native New Yorkers, and visit Native-run places such as the American Indian Community House and Relative Arts.", source: "Lynn Brown, BBC Travel (2024)" }
      ],
      // at: [lng, lat] for teachings tied to one spot; nearer ones come first.
      didYouKnow: [
        { id: "verrazzano-1524", title: "Did you know? About 30 boats crossed the harbor to see Verrazzano in 1524", text: "Giovanni da Verrazzano found the land at the harbor densely populated. People dressed in birds’ feathers of many colors came toward his boat with shouts of wonder, and about 30 small boats crossed the bay to see the strangers.", more: "He described the meeting in a letter to the King of France dated July 8, 1524.", source: "Giovanni da Verrazzano, letter to Francis I (1524), translated by Susan Tarrow in Lawrence C. Wroth (1970)" },
        { id: "wickquasgeck-trail", title: "Did you know? Broadway began as the Wickquasgeck Trail, a Native path", text: "Native people’s main trail ran the length of Manhattan, winding around swamps and rocky outcrops. The Dutch widened its southern end into their main street, and under the English it became Broadway.", more: "Around 1642 David de Vries wrote of a road “over which the Indians from Wickquasgeck passed daily.” The old trail follows Broadway up to about 23rd Street and again in Washington Heights, by way of St. Nicholas Avenue.", source: "New Netherland Institute, A Tour of New Netherland: Broadway; Michael Alexander King, SAH Archipedia; David de Vries (1853)", at: [-74.01339, 40.7053] },
        { id: "manna-hata-1609", title: "Did you know? Hudson’s mate wrote “Manna-hata” in 1609", text: "On October 2, 1609, Robert Juet of the Half Moon wrote of “that side of the river that is called Manna-hata,” one of the earliest written forms of Manhattan’s name.", more: "The voyage was violent. On September 6 an arrow from a canoe killed the sailor John Colman, and on October 2 the crew’s muskets and cannon killed about ten Native people.", source: "Robert Juet, journal of the Half Moon (1609)" },
        { id: "purchase-1626", title: "Did you know? The $24 legend comes from a 1626 letter about 60 guilders", text: "On November 5, 1626, Pieter Schaghen wrote from Amsterdam that the colonists had bought the island Manhattes from its Native people “for the value of 60 guilders.”", more: "Playwright Mary Kathryn Nagle (Cherokee Nation) explains that the Lenape did not see land as something to own and sell, and that in Lenapehoking women made the big decisions. Joe Baker (Delaware Tribe of Indians) of the Lenape Center calls the sale a “tenacious myth.”", source: "Pieter Schaghen’s letter (1626), New York State Library translation; Jenna Kunze, Native News Online (2022)" },
        { id: "corlears-1643", title: "Did you know? In 1643 soldiers killed about 40 sleeping people at Corlear’s Hook", text: "On the night of February 25–26, 1643, Governor Willem Kieft’s soldiers attacked Native families sheltering at Corlear’s Hook on the East River, killing about 40, and at Pavonia across the Hudson, killing about 80.", more: "The colonist David de Vries, who had argued against the attack, called it “a disgrace to our nation.”", source: "David de Vries, Voyages from Holland to America (1853), pp. 166–170", at: [-73.9789, 40.7117] },
        { id: "heye-1922", title: "Did you know? A museum of Native American art opened at Broadway and 155th Street in 1922", text: "George Gustav Heye founded the Museum of the American Indian in 1916, and it opened to the public at Audubon Terrace in Upper Manhattan in 1922.", more: "In 1989 a federal law made the museum part of the Smithsonian, as the National Museum of the American Indian.", source: "Smithsonian Institution Archives", at: [-73.94667, 40.83361] },
        { id: "heye-center-1994", title: "Did you know? The Smithsonian’s Native museum in New York opened at Bowling Green in 1994", text: "The National Museum of the American Indian opened its George Gustav Heye Center in the Alexander Hamilton U.S. Custom House on October 30, 1994, ten years before its museum in Washington, DC.", more: "Its exhibition Native New York tells stories such as that of the Mohawk ironworkers who helped build the city’s skyline.", source: "Smithsonian Institution Archives; Lynn Brown, BBC Travel (2024)", at: [-74.01375, 40.70406] },
        { id: "aich-1969", title: "Did you know? Native volunteers founded the American Indian Community House in 1969", text: "They set out to improve the lives of Native people in New York and to build understanding between cultures. Its members come from 72 different tribes.", more: "It is the oldest nonprofit in the city serving Native Americans, and it opens many of its talks and film screenings to the public.", source: "American Indian Community House; Lynn Brown, BBC Travel (2024)" },
        { id: "mohawk-ironworkers", title: "Did you know? Mohawk ironworkers helped build New York’s skyline", text: "Mohawk ironworkers from Kahnawake, near Montreal, worked high steel in New York, and their families made a Brooklyn neighborhood known as Little Caughnawaga.", more: "By the late 1950s an estimated 500 to 700 Mohawk people lived in Brooklyn, around Pacific and Nevins Streets in Boerum Hill.", source: "Lynn Brown, BBC Travel (2024); Brooklyn Public Library, Brooklynology (2009); On This Site, Little Caughnawaga", at: [-73.98309, 40.68545] },
        { id: "relative-arts-2022", title: "Did you know? Two Native designers run Relative Arts in the East Village", text: "Korina Emmerich (Puyallup) and Liana Shewey (Mvskoke) opened Relative Arts at 367 East 10th Street in 2022, a shop, open studio and community space for Native artists.", more: "It hosts classes, poetry readings and music. Shewey says the shop mainly keeps the doors open so the space can serve the community.", source: "FABnyc; Lynn Brown, BBC Travel (2024)", at: [-73.97876, 40.72657] },
        { id: "powwows", title: "Did you know? New York holds a powwow in Queens every summer", text: "The Thunderbird American Indian Powwow comes to the Queens County Farm Museum each summer, and every October an Indigenous Peoples’ Day festival gathers on Randall’s Island.", more: "Native events happen all year: talks, film screenings, walks and festivals across the five boroughs.", source: "Lynn Brown, BBC Travel (2024)" }
      ]
    };

    function arDistanceKm(a, b) {
      const rad = Math.PI / 180;
      const dLat = (b.lat - a.lat) * rad;
      const dLng = (b.lng - a.lng) * rad;
      const h = Math.sin(dLat / 2) ** 2 + Math.cos(a.lat * rad) * Math.cos(b.lat * rad) * Math.sin(dLng / 2) ** 2;
      return 12742 * Math.asin(Math.sqrt(h));
    }

    // Compass bearing (degrees from true north) from a to b.
    function arBearingDeg(a, b) {
      const rad = Math.PI / 180;
      const y = Math.sin((b.lng - a.lng) * rad) * Math.cos(b.lat * rad);
      const x = Math.cos(a.lat * rad) * Math.sin(b.lat * rad) - Math.sin(a.lat * rad) * Math.cos(b.lat * rad) * Math.cos((b.lng - a.lng) * rad);
      return (Math.atan2(y, x) / rad + 360) % 360;
    }

    // Points a bubble toward a real place, so the app floats it that way.
    // Not when the visitor is already there (the direction means nothing).
    function arToward(item, here, target) {
      if (!here || !target || !Number.isFinite(target.lat) || !Number.isFinite(target.lng)) return item;
      const metres = arDistanceKm(here, target) * 1000;
      return metres < 40 ? item : { ...item, bearing_deg: Math.round(arBearingDeg(here, target) * 10) / 10, distance_m: Math.round(metres) };
    }

    // A find's GPS point (where its photo was taken), so the app floats it at
    // that spot instead of anywhere. Older apps use the direction alone.
    function arAtSpot(item, here, lat, lng) {
      const spot = { lat: Number(lat), lng: Number(lng) };
      if (lat == null || lng == null || !Number.isFinite(spot.lat) || !Number.isFinite(spot.lng)) return item;
      const placed = { ...item, spot };
      return here ? { ...placed, bearing_deg: Math.round(arBearingDeg(here, spot) * 10) / 10, distance_m: Math.round(arDistanceKm(here, spot) * 1000) } : placed;
    }

    function arStoryTitle(caption) {
      const first = (caption.match(/^.*?[.!?](?=\s|$)/) || [caption])[0].replace(/[.!?]$/, "");
      // A long sentence still gives a whole idea up to its first semicolon or colon.
      const clause = first.split(/\s*[;:]\s/)[0];
      return first && first.length <= 90 ? first : clause && clause.length <= 90 ? clause : "A photo story shared near here";
    }

    function arStoryItem(story, here) {
      return arAtSpot({
        id: `story-${story.id}`, layer: "family", kind: "photo", placement: "discover",
        // The title is what the photo shows (its caption's first sentence), not who shared it.
        title: arStoryTitle(arText(story.caption)),
        caption: arText(story.caption),
        credit: [story.author_name ? `Shared by ${arText(story.author_name)}` : "", story.created_at ? new Date(story.created_at).toLocaleDateString() : ""].filter(Boolean).join(" · "),
        image: arAsset(story.photo)
      }, here, story.latitude, story.longitude);
    }

    function arPlantItem(plant, here) {
      return arAtSpot({
        id: `plant-${plant.id}`, layer: "archival", kind: "note", placement: "discover",
        title: arText(plant.common_name || "A plant found here"),
        // Placeholder guidance ("Connect this observation…") isn't knowledge; leave it out.
        caption: [plant.scientific_name, plant.algonquian_word ? `Algonquian: ${plant.algonquian_word}` : "",
          /^connect this observation/i.test(plant.indigenous_context || "") ? "" : plant.indigenous_context]
          .map(part => arText(part).replace(/\.$/, "")).filter(Boolean).join(". "),
        credit: plant.author_name ? `Found by ${arText(plant.author_name)}` : "Community plant find",
        image: arAsset(plant.photo)
      }, here, plant.observation_latitude, plant.observation_longitude);
    }

    const arShared = record => !/rejected|deleted/i.test(record.status || "");

    // Photo stories and plant IDs, a plant posted with a photo story shown
    // once (as the story).
    function arFinds(stories, plants, here) {
      const storyPlants = new Set(stories.map(story => String(story.plant_observation?.id ?? story.plant_observation ?? "")));
      return [...stories.map(story => arStoryItem(story, here)),
        ...plants.filter(plant => !storyPlants.has(String(plant.id))).map(plant => arPlantItem(plant, here))];
    }

    function arShuffled(list, random = Math.random) {
      const copy = list.slice();
      for (let i = copy.length - 1; i > 0; i--) {
        const j = Math.floor(random() * (i + 1));
        [copy[i], copy[j]] = [copy[j], copy[i]];
      }
      return copy;
    }

    // Plain text for the AR cards (summaries are stored with HTML entities).
    function arText(value) {
      const entities = { amp: "&", quot: "\"", "#39": "'", "#x27": "'", apos: "'", lt: "<", gt: ">", nbsp: " ", ldquo: "“", rdquo: "”", lsquo: "‘", rsquo: "’", mdash: "—", ndash: "–", hellip: "…" };
      return String(value || "").replace(/<[^>]*>/g, " ").replace(/&(amp|quot|#39|#x27|apos|lt|gt|nbsp|[lr][ds]quo|[mn]dash|hellip);/g, (match, name) => entities[name])
        .replace(/\s+/g, " ").trim();
    }

    // "_____ nutap" names a place as the people's own name: never with an English plural
    // "s" (Jeremy, 2026-12-12: "Should just say secatogue nutap. Make sure no others add
    // a s"). Some older site titles carry one ("Secatogues", "Merricks", "Massapequas"). What a title
    // explains in brackets is not part of the name: "Poospatuck Reservation (Unkechaug Nation)".
    const AR_PEOPLES = new Set(["canarsie", "rockaway", "matinecock", "merrick", "massapequa", "secatogue", "nissequogue",
      "setauket", "unkechaug", "unquachog", "patchogue", "poospatuck", "shinnecock", "corchaug", "cutchogue", "manhansett",
      "montaukett", "montauk", "lenape", "munsee"]);
    function arNutapName(title) {
      return String(title || "").replace(/\s*\([^()]*\)\s*$/, "").replace(/[A-Za-z]+s\b/g, word => AR_PEOPLES.has(word.slice(0, -1).toLowerCase()) ? word.slice(0, -1) : word);
    }

    function arInsideRing(point, ring) {
      let inside = false;
      for (let i = 0, j = ring.length - 1; i < ring.length; j = i++) {
        const [xi, yi] = ring[i];
        const [xj, yj] = ring[j];
        if ((yi > point.lat) !== (yj > point.lat) && point.lng < (xj - xi) * (point.lat - yi) / (yj - yi) + xi) inside = !inside;
      }
      return inside;
    }

    function arInsideGeometry(point, geometry) {
      if (!Array.isArray(geometry?.coordinates)) return false;
      const polygons = geometry.type === "Polygon" ? [geometry.coordinates] : geometry.type === "MultiPolygon" ? geometry.coordinates : [];
      return polygons.some(polygon => arInsideRing(point, polygon[0] || []) && !polygon.slice(1).some(hole => arInsideRing(point, hole)));
    }

    // A rough middle of a point or polygon, for distances.
    function arGeometryCentre(geometry) {
      if (geometry?.type === "Point") return { lng: Number(geometry.coordinates[0]), lat: Number(geometry.coordinates[1]) };
      const points = JSON.stringify(geometry?.coordinates || []).match(/-?\d+(\.\d+)?,-?\d+(\.\d+)?/g) || [];
      if (!points.length) return null;
      const pairs = points.map(pair => pair.split(",").map(Number));
      const xs = pairs.map(pair => pair[0]);
      const ys = pairs.map(pair => pair[1]);
      return { lng: (Math.min(...xs) + Math.max(...xs)) / 2, lat: (Math.min(...ys) + Math.max(...ys)) / 2 };
    }

    // Land-history entries describe a site; the shape is the site's own.
    function arEntryGeometry(entry) {
      const site = (state.sites || []).find(item => Number(item.id) === Number(entry.siteId) || item.slug === entry.slug);
      const shape = site?.displayGeometry || site?.geojson || null;
      if (typeof shape !== "string") return shape;
      try {
        return JSON.parse(shape);
      } catch {
        return null;
      }
    }

    function arLandEntries() {
      return (window.NLI_LAND_HISTORY_DATA?.entries || []).filter(entry => entry.reviewStatus !== "draft");
    }

    function arSource(entry) {
      return (entry.sources || []).map(source => source.citation).filter(Boolean)[0] || "On This Site land history";
    }

    // Clips about one land-history entry: its story, its history, and how
    // to visit respectfully.
    function arLandClips(entry, prefix = "") {
      const credit = arSource(entry);
      // The entries' sensitivity notes are editors' notes; as on the map, visitors are
      // told only when a place is private tribal land.
      const respect = /private tribal land/i.test(entry.sensitivity || "") ? " This is private tribal land: visit only with the Nation's permission." : "";
      // A date leads the card; a period description ("Colonial land agreements to the
      // present") doesn't read as a sentence, and the title already sets the scene.
      const when = /\d/.test(entry.dateLabel || "") ? `${arText(entry.dateLabel)}. ` : "";
      const clips = [{
        id: `${prefix}land-${entry.slug}`, layer: "archival", kind: "note", placement: "discover",
        title: arText(entry.title), caption: `${when}${arText(entry.description)}${respect}`, credit
      }];
      if (entry.historicalContext) clips.push({
        id: `${prefix}land-context-${entry.slug}`, layer: "archival", kind: "note", placement: "discover",
        title: `${arText(entry.title)}: the history`, caption: arText(entry.historicalContext), credit
      });
      if (arText(entry.community).length >= 60) clips.push({
        id: `${prefix}land-community-${entry.slug}`, layer: "archival", kind: "note", placement: "discover",
        title: `${arText(entry.title)}: the people`, caption: arText(entry.community), credit
      });
      return clips;
    }

    // Biography people with a documented place within reach, at their nearest place.
    // Each person of the past (before 1900) takes the next of `words` and asks it;
    // the words left over are the caller's to show on their own.
    function arPeople(point, withinKm, limit, here = point, words = [], random = Math.random) {
      const people = window.NLI_BIOGRAPHY_PATH_DATA || {};
      return Object.entries(people)
        .map(([slug, person]) => {
          const near = (person.places || [])
            .filter(place => Array.isArray(place.coordinates))
            .map(place => ({ place, km: arDistanceKm(point, { lng: Number(place.coordinates[0]), lat: Number(place.coordinates[1]) }) }))
            .sort((a, b) => a.km - b.km)[0];
          return near && near.km <= withinKm ? { slug, person, ...near } : null;
        })
        .filter(Boolean)
        .sort((a, b) => a.km - b.km)
        .slice(0, limit)
        .map(({ slug, person, place }) => {
          const intro = arText((state.wikiArticles || []).find(article => article.slug === slug)?.summary);
          const name = arText(person.mapLabel || person.title);
          const when = place.dateLabel ? arText(place.dateLabel) : "";
          // The title is what happened near here and when (a whole idea, not just a name);
          // the card says who they were, and opening it adds why the moment mattered.
          const why = `${arText(place.reason)} This happened at ${arText(place.place)}${when ? `, ${when}` : ""}.`;
          const historical = (person.places || []).some(stop => stop.sort_key > 0 && stop.sort_key < 19000000);
          const word = historical ? words.shift() : null;
          if (word) {
            // Who they were and what happened here, then the word, as if you met.
            const moment = `${arText(place.eventTitle)}${when ? ` (${when})` : ""}.`;
            const ask = `If you met ${name} here, you might hear “${word.algonquian}.” What does it mean?`;
            // Who they were comes first: the floating card shows it, and opening it adds the rest.
            const first = intro ? (intro.match(/^.*?[.!?](?=\s|$)/) || [intro])[0] : "";
            return arToward({
              ...arWordCard(word, random),
              id: `person-${slug}`, title: name, name,
              prompt: `${[first, moment].filter(Boolean).join(" ")}\n\n${ask}`,
              caption: `“${word.algonquian}” is ${arWordLanguage(word)}.\n\n${why}`,
              more: intro,
              credit: `From the On This Site biography "${arText(person.title)}"; the word from ${word.source}`,
              figure: AR_PERSON_ICON
            }, here, { lng: Number(place.coordinates[0]), lat: Number(place.coordinates[1]) });
          }
          return arToward({
            id: `person-${slug}`, layer: "archival", kind: "note", placement: "discover",
            title: `${arText(place.eventTitle)}${when ? ` (${when})` : ""}`, name,
            caption: intro || why, more: intro ? why : "",
            credit: `From the On This Site biography "${arText(person.title)}"`,
            figure: AR_PERSON_ICON
          }, here, { lng: Number(place.coordinates[0]), lat: Number(place.coordinates[1]) });
        });
    }

    // Words for the language questions: greetings first, since they are what
    // people say on meeting.
    function arPickWords(count, random) {
      const words = window.NLI_LANGUAGE_QUIZ_WORDS || [];
      const greetings = words.filter(word => /greeting|thank you/.test(word.english));
      return [...arShuffled(greetings, random), ...arShuffled(words.filter(word => !greetings.includes(word)), random)].slice(0, count);
    }

    // Which recorded language a word comes from.
    function arWordLanguage(word) {
      const source = String(word.source || "");
      return /jefferson/i.test(source) ? "an Unkechaug word, written down by Thomas Jefferson in 1791"
        : /harrington/i.test(source) ? "a Shinnecock word, written down by M. R. Harrington in 1903"
          : "a word in one of Long Island’s Algonquian languages";
    }

    // A word to learn, with three answers to choose from. Only people speak:
    // arPeople gives a word to a person of the past; on its own it is just a word.
    function arWordCard(word, random) {
      const words = window.NLI_LANGUAGE_QUIZ_WORDS || [];
      const others = arShuffled(words.filter(other => other.english !== word.english), random).slice(0, 2).map(other => other.english);
      return {
        id: `word-${word.id}`, layer: "language", kind: "phrase", placement: "discover",
        title: "", word: word.algonquian, meaning: word.english,
        choices: arShuffled([word.english, ...others], random),
        prompt: `“${word.algonquian}” is ${arWordLanguage(word)}. What does it mean?`,
        caption: `“${word.algonquian}” is ${arWordLanguage(word)}.`,
        credit: word.source
      };
    }

    // A site page's article sections, read for AR in this order.
    const AR_SECTIONS = [
      ["introduction_content", "Welcome"],
      ["history_content", "History"],
      ["oral_history_content", "Oral history"],
      ["translation_content", "What the name means"],
      ["legends_and_lore_content", "Legends and lore"],
      ["artifacts_content", "Material Culture"],
      ["colonial_description_content", "In colonial records"],
      ["land_loss_content", "How the land was lost"],
      ["preservation_content", "Caring for this place"]
    ];
    const AR_SITE_FIELDS = ["title", "slug", "summary", "why_this_matters", "listing_image_url", "listing_image_alt", ...AR_SECTIONS.map(([field]) => field)].join(",");
    const AR_PHOTOS = 6;
    const AR_READINGS = 4;
    // Nearby sites float up as signs in the sky, each in its real direction (sky: true),
    // last of all: the reason to go and visit. Within 5 km, or up to 15 km to find five.
    const AR_NEARBY_PLACES = 8;
    const AR_NEARBY_KM = 5;
    const AR_NEARBY_MIN = 5;
    const AR_NEARBY_FAR_KM = 15;
    // At most this many bubbles in all; what is around you gives way first.
    const AR_MAX_ITEMS = 40;
    // The "You are here" marker lists this many of them.
    const AR_HERE_NEARBY = 3;
    // Other land history (a reservation, a park…) only when you are inside it, or this
    // close to a point.
    const AR_INSIDE_POINT_KM = 0.3;

    function arKm(km) {
      return km < 1 ? `${Math.round(km * 1000)} m` : `${km.toFixed(1)} km`;
    }

    // One short line for a sky sign: the summary's first sentence, at most ~90 characters.
    function arBrief(value) {
      const text = arText(value);
      const sentence = (text.match(/^.*?[.!?](?=\s|$)/) || [text])[0];
      if (sentence.length <= 90) return sentence;
      const cut = sentence.lastIndexOf(" ", 88);
      return `${sentence.slice(0, cut > 40 ? cut : 88)}…`;
    }

    // Photos and their captions in an article section's HTML.
    // Each photo also carries the article text around it (the paragraph
    // after it, else the one before), so a card explains what you see.
    function arPhotos(html, section) {
      const parts = String(html || "").split(/(<figure[\s\S]*?<\/figure>|<img[^>]*>)/i);
      const photos = [];
      for (let i = 1; i < parts.length; i += 2) {
        const block = parts[i];
        const src = (block.match(/<img[^>]*?\ssrc="(https:[^"]+)"/i) || [])[1] || "";
        if (!src) continue;
        const caption = arText((block.match(/<figcaption[^>]*>([\s\S]*?)<\/figcaption>/i) || [])[1] || (block.match(/\salt="([^"]*)"/i) || [])[1] || "");
        // The paragraph right after the photo, unless it is a source note.
        const after = arReading(parts[i + 1], 700).split("\n\n").filter(text => text.length >= 60 && !/\baccessed\b|\bretrieved\b/i.test(text));
        // An alt text without spaces is a file name, not a caption.
        photos.push({ src, caption: /\s/.test(caption) ? caption : "", context: after[0] || "", section });
      }
      return photos;
    }

    // A short title from a caption: its first sentence or clause (not cut at
    // "no." or an initial), without parentheses, trimmed.
    function arCaptionTitle(caption) {
      const first = caption.replace(/\s*\([^)]*\)/g, "").split(/[;:]\s|(?<=[a-z0-9]{3}\.)\s(?=[A-Z])|\s(?=From\s)/)[0].replace(/\.$/, "");
      return first.length <= 70 ? first : `${first.slice(0, first.lastIndexOf(" ", 66))} …`;
    }

    // Photos grouped in a gallery have no paragraph beside them; find the
    // page's paragraph about what the photo shows instead (it has to share
    // at least two distinctive words with the caption).
    const AR_COMMON_WORDS = new Set("shinnecock reservation nation indian indians photo image courtesy from with that this their there were which when where what original history article page".split(" "));
    function arRelatedPassage(caption, paragraphs) {
      const words = [...new Set((caption.toLowerCase().match(/[a-z]{4,}/g) || []).filter(word => !AR_COMMON_WORDS.has(word)))];
      let best = null;
      let bestScore = 1;
      paragraphs.forEach(paragraph => {
        const text = paragraph.toLowerCase();
        const score = words.filter(word => text.includes(word)).length;
        if (score > bestScore) {
          best = paragraph;
          bestScore = score;
        }
      });
      return best || "";
    }

    // A section's text without its photos and captions, keeping its
    // paragraphs and subheadings apart, ending on a sentence.
    function arReading(html, limit = 1400) {
      const marked = String(html || "").replace(/<figure[\s\S]*?<\/figure>/gi, " ")
        .replace(/<\/(p|h[1-6]|li|blockquote)>|<br\s*\/?>/gi, " ¶ ");
      const text = arText(marked).split(/\s*¶\s*/).filter(Boolean).join("\n\n");
      if (text.length <= limit) return text;
      const cut = text.slice(0, limit);
      return `${cut.slice(0, Math.max(cut.lastIndexOf(". ") + 1, limit * 0.6))} …`;
    }

    // The full page of a site (its article sections), fetched when AR opens.
    async function arSiteDetail(slug) {
      try {
        const response = await fetch(`${DIRECTUS}/items/sites?limit=1&filter[publication_status][_eq]=published&filter[slug][_eq]=${encodeURIComponent(slug)}&fields=${AR_SITE_FIELDS}`,
          { signal: AbortSignal.timeout ? AbortSignal.timeout(6000) : undefined });
        return response.ok ? (await response.json()).data?.[0] || null : null;
      } catch {
        return null;
      }
    }

    function arSiteImage(siteId) {
      const site = (state.sites || []).find(item => Number(item.id) === Number(siteId));
      return site?.listing_image_url || site?.listing_image_thumb_url || "";
    }

    function arScene(title, items, random, here = null, ordered = false) {
      return { schema: 1, site_id: "nearby", title, here: here ? { lat: here.lat, lng: here.lng } : undefined, items: ordered ? items : arShuffled(items, random) };
    }

    // The app shows bubbles in list order: the land's own stories first, with
    // one of everything else after every two of them.
    function arInterleave(first, rest, every = 2) {
      const out = [];
      let next = 0;
      first.forEach((item, index) => {
        out.push(item);
        if ((index + 1) % every === 0 && next < rest.length) out.push(rest[next++]);
      });
      return out.concat(rest.slice(next));
    }

    // The point of a shape nearest to you, and how far away it is.
    function arNearestPoint(here, geometry) {
      const pairs = JSON.stringify(geometry?.coordinates || []).match(/-?\d+(\.\d+)?,-?\d+(\.\d+)?/g) || [];
      let best = null;
      pairs.forEach(pair => {
        const [lng, lat] = pair.split(",").map(Number);
        const km = arDistanceKm(here, { lng, lat });
        if (!best || km < best.km) best = { lng, lat, km };
      });
      return best;
    }

    // The ancestral land you are on; between mapped lands, the nearest one
    // within reach (with how far it is).
    function arHomelands(here, entries) {
      const lands = entries.filter(entry => entry.isAncestralLand);
      const inside = lands.filter(entry => arInsideGeometry(here, arEntryGeometry(entry)));
      if (inside.length) return inside.map(entry => ({ entry, near: null }));
      const nearest = lands.map(entry => ({ entry, near: arNearestPoint(here, arEntryGeometry(entry)) }))
        .filter(item => item.near && item.near.km <= AR_NEIGHBOUR_KM)
        .sort((a, b) => a.near.km - b.near.km)[0];
      return nearest ? [nearest] : [];
    }

    // An ancestral land's own page, read for AR: its sections (unless the land has
    // its own teachings) and captioned photos.
    function arLandPageItems(entry, page, readings = true) {
      if (!page) return [];
      const title = arText(entry.title);
      const items = !readings ? [] : AR_SECTIONS
        // The land's own history card already tells its history.
        .filter(([field]) => !(field === "history_content" && entry.historicalContext))
        .map(([field, label]) => ({ label, text: arReading(page[field]) }))
        .filter(reading => reading.text.length >= 120)
        .slice(0, AR_LAND_READINGS)
        .map(reading => ({
          id: `land-reading-${entry.slug}-${reading.label.toLowerCase().replace(/[^a-z]+/g, "-")}`, layer: "archival", kind: "note", placement: "discover",
          title: `${title}: ${reading.label}`, caption: reading.text, credit: `From the On This Site page on ${title}`
        }));
      AR_SECTIONS.flatMap(([field, label]) => arPhotos(page[field], label))
        .filter(photo => photo.caption)
        .slice(0, AR_LAND_PHOTOS)
        .forEach((photo, index) => items.push({
          id: `land-photo-${entry.slug}-${index}`, layer: "archival", kind: "note", placement: "discover",
          title: arCaptionTitle(photo.caption), caption: [photo.caption, photo.context].filter(Boolean).join("\n\n"),
          credit: `From "${photo.section}" on the On This Site page for ${title}`, image: photo.src
        }));
      return items;
    }

    // Native place names around you, each pointing its way. They are the
    // land's own names, so they need no visit to a site. A summary that is
    // about a reference (Tooker's records) rather than the place is left out,
    // as are sentences about where the map marker sits.
    function arPlaceNames(here, skip, sitePages = {}) {
      return (state.sites || [])
        .filter(site => site.site_type === "placename" && site.slug !== AR_ISLAND_SLUG && !skip.has(site.slug)
          && Array.isArray(site.center) && site.summary && !/tooker/i.test(site.summary) && !arSensitiveSite(site))
        .map(site => ({ site, centre: { lng: Number(site.center[0]), lat: Number(site.center[1]) },
          caption: arText(site.summary).split(/(?<=[.!?])\s+/).filter(sentence => !/\bmap (point|marker)|\bmarker\b|\bgeneral location\b/i.test(sentence)).join(" ") }))
        .map(item => ({ ...item, km: arDistanceKm(here, item.centre) }))
        .filter(item => item.km <= AR_PLACE_NAME_KM && item.caption.length >= 40)
        .sort((a, b) => a.km - b.km)
        .slice(0, AR_PLACE_NAMES)
        .map(({ site, centre, caption }) => {
          const page = arSiteMore(sitePages[site.slug], site.summary);
          const card = arFillCard(caption, page);
          return arToward({
            id: `placename-${site.slug}`, layer: "archival", kind: "note", placement: "discover",
            title: `Native place name: ${arText(site.title)}`, caption: card,
            more: arMoreThan(card, page.split("\n\n")),
            credit: "On This Site", image: site.listing_image_url || site.listing_image_thumb_url || undefined
          }, here, centre);
        });
    }

    // A one-line summary borrows the next whole sentences of its page (up to what a
    // floating card shows), so the card itself says what the name means or recalls.
    function arFillCard(caption, more) {
      if (caption.length >= 140 || !more) return caption;
      let card = caption;
      for (const sentence of more.split(/\n\n|(?<=[.!?])\s+(?=[A-Z“"])/)) {
        if (!sentence || (card + " " + sentence).length > 240) break;
        card = `${card} ${sentence}`;
      }
      return card;
    }

    // A teaching as a bubble: the card shows the teaching, opening it adds more;
    // its source is small print in the opened card.
    function arLearning(learning, slug, title = learning.title) {
      return {
        id: `learn-${slug}-${learning.id}`, layer: "archival", kind: "note", placement: "discover",
        title, caption: learning.text, more: learning.more || "", credit: learning.source
      };
    }

    // What an opened card adds for a site: why it matters and the opening of its
    // page's sections, without what the card already shows, sentences about the map
    // marker, or Tooker (references stay in the small print).
    const AR_MORE_SECTIONS = ["introduction_content", "history_content", "oral_history_content", "preservation_content", "artifacts_content", "land_loss_content"];
    function arSiteMore(page, shown = "") {
      if (!page) return "";
      // The elders' catalogue lists (resource by resource, with page numbers) read
      // better on the page itself.
      const reading = AR_MORE_SECTIONS.flatMap(field => arReading(page[field], 600).split("\n\n"))
        .filter(part => !/\bPDF pp?\.|catalogue names .* in its resource accounts/i.test(part));
      return arMoreThan(shown, [arText(page.why_this_matters), ...reading]);
    }

    // Parts of a longer text not already on the card, without sentences about the
    // page or map, or naming Tooker; whole sentences, at most about 700 characters.
    function arMoreThan(shown, parts) {
      const already = arText(shown);
      const keep = sentence => sentence.length >= 25 && !already.includes(sentence)
        && !/tooker|\bmap (point|marker)|\bmarker\b|see references|sources? for|\baccessed\b|\b(below|above)\b|historic moments/i.test(sentence);
      const kept = parts.map(part => String(part || "").split(/(?<=[.!?])\s+(?=[A-Z“"])/).filter(keep).join(" "))
        .filter(part => part.length >= 60);
      let more = [...new Set(kept)].join("\n\n");
      if (more.length > 700) more = more.slice(0, more.lastIndexOf(". ", 700) + 1);
      return more.replace(/\s*…$/, "");
    }

    // The homelands beside the one you are on, pointing toward their nearest edge,
    // each with its first two teachings (their titles already name the land); opening
    // one says where that homeland begins.
    function arNeighbours(here, homelands, entries) {
      const own = new Set(homelands.map(({ entry }) => entry.slug));
      return entries
        .filter(entry => entry.isAncestralLand && !own.has(entry.slug))
        .map(entry => ({ entry, near: arNearestPoint(here, arEntryGeometry(entry)) }))
        .filter(item => item.near && item.near.km <= AR_NEIGHBOUR_KM)
        .sort((a, b) => a.near.km - b.near.km)
        .slice(0, AR_NEIGHBOURS)
        .flatMap(({ entry, near }) => {
          const title = arText(entry.title);
          const image = arSiteImage(entry.siteId) || undefined;
          const learnings = (AR_LEARNINGS.lands[entry.slug] || []).slice(0, 2);
          const where = `${title}, a neighbouring homeland, begins about ${arKm(near.km)} from here, in the direction of this bubble.`;
          const items = learnings.length
            ? learnings.map(learning => arLearning(learning, `neighbour-${entry.slug}`))
            : [{ ...arLandClips(entry, "neighbour-")[0], title: `${title} is a neighbouring homeland` }];
          return items.map(item => arToward({ ...item, image, more: [where, item.more].filter(Boolean).join("\n\n") }, here, near));
        });
    }

    // Other land history (a reservation, a preserve, a court case's place) only
    // where you stand: inside its shape, or right beside its point.
    function arLandHere(here, entries) {
      return entries
        .filter(entry => !entry.isAncestralLand)
        .map(entry => ({ entry, geometry: arEntryGeometry(entry) }))
        .filter(({ geometry }) => geometry?.type === "Point"
          ? arDistanceKm(here, arGeometryCentre(geometry)) <= AR_INSIDE_POINT_KM
          : arInsideGeometry(here, geometry))
        .slice(0, 3)
        .map(({ entry }) => {
          const [clip] = arLandClips(entry);
          const respect = entry.sensitivity ? ` ${arText(entry.sensitivity)}` : "";
          // Opening it adds the history and the people.
          const caption = `${arText(entry.description)}${respect}`;
          const more = arMoreThan(caption, [arText(entry.historicalContext), arText(entry.community)]);
          // A regional entry's title already explains itself; a single place says you are there.
          const title = entry.modeOnly ? arText(entry.title) : `Where you stand: ${arText(entry.title)}`;
          return { ...clip, title, caption, more, image: arSiteImage(entry.siteId) || undefined, site_id: Number(entry.siteId) || undefined };
        });
    }

    // Nearby sites with a photo and a summary, nearest first: within 5 km, or
    // as far as 15 km to find five.
    function arNearbySites(here, skipSites) {
      const all = (state.sites || [])
        .filter(site => Array.isArray(site.center) && site.summary && (site.listing_image_url || site.listing_image_thumb_url) && !arSensitiveSite(site)
          && !skipSites.has(Number(site.id)) && !(site.site_type === "placename" && /tooker/i.test(site.summary)))
        .map(site => ({ site, km: arDistanceKm(here, { lng: Number(site.center[0]), lat: Number(site.center[1]) }) }))
        .filter(item => item.km <= AR_NEARBY_FAR_KM)
        .sort((a, b) => a.km - b.km);
      const close = all.filter(item => item.km <= AR_NEARBY_KM);
      return (close.length >= AR_NEARBY_MIN ? close : all.slice(0, AR_NEARBY_MIN)).slice(0, AR_NEARBY_PLACES);
    }

    // Far from the map (in Middletown, Connecticut, say: no mapped ancestral land
    // within 25 km) there are no stories of the place to show around you. Every
    // spot on Long Island is within 10 km of one; the Connecticut shore, Westchester
    // and New Jersey near the city are within 25 km and keep the full AR.
    const AR_FAR_KM = 25;
    function arFarFromMap(here, entries) {
      return !entries.some(entry => {
        if (!entry.isAncestralLand) return false;
        const geometry = arEntryGeometry(entry);
        return arInsideGeometry(here, geometry) || (arNearestPoint(here, geometry)?.km ?? Infinity) <= AR_FAR_KM;
      });
    }

    // There AR floats one orb, an invitation to open AR on Long Island, and keeps
    // the visitor's stickers and flags to place wherever you are. far drops the app's
    // "found" count; place_invite has it point out its Place button, which the
    // orb's card also opens (action). Phones without full AR (camera only) have
    // no Place button.
    function arFarScene(here) {
      const canPlace = Boolean(window.AndroidApp?.isArSupported?.() || iosAr()?.canPlace);
      const nearest = (state.sites || [])
        .filter(site => Array.isArray(site.center) && site.summary && !arSensitiveSite(site))
        .map(site => ({ site, km: arDistanceKm(here, { lng: Number(site.center[0]), lat: Number(site.center[1]) }) }))
        .sort((a, b) => a.km - b.km)[0];
      const island = (state.sites || []).find(site => site.slug === AR_ISLAND_SLUG);
      const invite = {
        id: "invite-long-island", layer: "archival", kind: "note", placement: "discover",
        title: "Visit Long Island for the full AR experience",
        caption: [
          "On Long Island (Paumanok), AR fills the space around you with the stories of the land you stand on. Open it there to see them.",
          canPlace ? "Here, you can still place the stickers and flags you have earned: tap Place, left of the shutter." : ""
        ].filter(Boolean).join("\n\n"),
        more: [
          "There, AR opens on a pin naming the ancestral land you are on, then its teachings, Native place names, neighbouring homelands, people and words, with the nearby sites rising as signs in their real directions.",
          nearest ? `The nearest place on the map, ${arText(nearest.site.title)}, is ${Math.round(nearest.km)} km (${Math.round(nearest.km / 1.609)} miles) from you.` : ""
        ].filter(Boolean).join("\n\n"),
        credit: "On This Site", image: island ? arSiteImage(island.id) || undefined : undefined,
        action: canPlace ? "place" : undefined
      };
      const siteBySlug = slug => (state.sites || []).find(site => site.slug === slug && !arSensitiveSite(site));
      const imageOf = slug => {
        const site = siteBySlug(slug);
        return site ? arSiteImage(site.id) || undefined : undefined;
      };
      // Planning a trip before arriving (Jeremy, 2026-12-11: "native tourism tips and shops, how to
      // support native peeps and plan trip before arrival on Long Island"). Facts from the places' own
      // entries; Ma's House's days are those on the Shinnecock Monument's Visit Ma's House slide.
      const visit = [
        {
          id: "far-plan-visit", layer: "archival", kind: "note", placement: "discover",
          title: "Plan your visit around the Shinnecock Powwow, every Labor Day weekend",
          caption: [
            "The Shinnecock Powwow, formally organized in 1946, is held on the Shinnecock Indian Reservation in Southampton every Labor Day weekend and is open to the public. Over its four days it draws more than 15,000 people each day.",
            `The next Labor Day is Monday, ${arNextLaborDay()}.`
          ].join(" "),
          more: [
            "Before you travel, check the days and hours of the places you want to see, and look for other public gatherings, such as the Setalcott Corn Festival Pow-Wow in Setauket, whose dates vary by year.",
            "The Shinnecock and Unkechaug reservations are home communities with their own governments: visit during public events and open hours, and leave sacred places and burial grounds undisturbed.",
            "Once you arrive, open AR at the places on the map: each one tells its own story where it stands."
          ].join("\n\n"),
          credit: "On This Site", image: imageOf("shinnecock-powwow-grounds")
        },
        {
          id: "far-native-places", layer: "archival", kind: "note", placement: "discover",
          title: "Native-led places to visit on Long Island",
          caption: "The Shinnecock Nation Cultural Center and Museum in Southampton is Shinnecock-owned and operated, dedicated to Shinnecock and Eastern Woodland history, culture and art. Ma's House & BIPOC Art Studio, a Native-led arts organization on the Shinnecock Indian Reservation, is open Thursdays and Sundays, 10 AM to 5 PM.",
          more: "Ma's House holds artist residencies, exhibitions, a shared studio and library, and art and history programs, at 159 Old Point Road, Southampton.",
          credit: "On This Site", image: imageOf("shinnecock-nation-cultural-center-and-museum")
        },
        // Jeremy, 2026-12-12: "Montauk lighthouse Montauk exhibit ... Other long term native art exhibits".
        // The lighthouse museum's exhibits include the Montaukett (travel guides; the Montauk Historical
        // Society's own site was behind a check); the rest from the places' entries on the map.
        {
          id: "far-long-term", layer: "archival", kind: "note", placement: "discover",
          title: "Long-standing Native exhibits on Long Island",
          caption: "At Wamponamon, Long Island's eastern end, the Montauk Point Lighthouse Museum includes the Montaukett people among its exhibits. In Montauk too, the Montaukett Indian Museum at Second House keeps Native collections; David Bunn Martine's appointment as its director was reported in October 2026.",
          more: [
            "The Shinnecock Nation Cultural Center and Museum in Southampton is Shinnecock-owned and operated, and the Southold Indian Museum opened its museum building in 1962.",
            "Several of these museums keep seasonal hours: check before you travel."
          ].join("\n\n"),
          credit: "On This Site"
        },
        ...arCollectionCards(here),
        ...arOnViewCards(),
        {
          id: "far-shop-native", layer: "archival", kind: "note", placement: "discover",
          title: "Shop Native before you arrive",
          caption: "Ma's House sells art, books and goods at mashouse.studio/store, among them the Shinnecock Speaks exhibit catalog, Ma's House Honey and the Ma's House hat.",
          more: [
            "Buying directly from Native artists and Native-led organizations puts the money where the work is made.",
            "The stories on this map are in print in On This Site: Native Long Island (Edition 2), sold on Amazon."
          ].join("\n\n"),
          credit: "On This Site", image: imageOf("mas-house")
        },
        {
          id: "far-support", layer: "archival", kind: "note", placement: "discover",
          title: "How to support Native Long Island from wherever you are",
          caption: "Buy from and give to Native artists and Native-led organizations, come to public events like the Shinnecock Powwow, which is also a fundraiser for the Nation, and learn whose homeland each place is before you visit.",
          more: [
            "Shinnecock Hills is sacred Shinnecock land and a burial landscape, at the center of land-loss history, preservation fights and disputes over development. Standing with Shinnecock land rights there is part of LandBack.",
            "Ma's House is a New York nonprofit, and On This Site is kept going by its visitors: see Support on nativelongisland.com."
          ].join("\n\n"),
          credit: "On This Site", image: imageOf("shinnecock-indian-reservation")
        }
      ];
      const scene = arScene("Away from Long Island", [invite, ...visit], Math.random, here, true);
      scene.far = true;
      if (canPlace) scene.place_invite = true;
      scene.portal = arPortalPlaces();
      return scene;
    }

    // Monday, the first in September: this year's Labor Day, or next year's once it has passed.
    function arNextLaborDay(now = new Date()) {
      const laborDay = year => {
        const first = new Date(year, 8, 1);
        return new Date(year, 8, 1 + ((8 - first.getDay()) % 7));
      };
      const today = new Date(now.getFullYear(), now.getMonth(), now.getDate());
      let day = laborDay(now.getFullYear());
      if (day < today) day = laborDay(now.getFullYear() + 1);
      return day.toLocaleDateString("en-US", { month: "long", day: "numeric", year: "numeric" });
    }

    function arDayKey(date) {
      return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, "0")}-${String(date.getDate()).padStart(2, "0")}`;
    }

    function arDateLabel(key) {
      const [year, month, day] = String(key).split("-").map(Number);
      return new Date(year, month - 1, day).toLocaleDateString("en-US", { month: "long", day: "numeric", year: "numeric" });
    }

    function arAssetUrl(value) {
      const id = value && typeof value === "object" ? value.id : value;
      return id ? `${DIRECTUS}/assets/${id}?width=1200&quality=82&format=jpg&withoutEnlargement=true` : "";
    }

    // On This Site in public collections, far from Long Island (Jeremy, 2026-12-12: "places where the on
    // this site artworks are part of permanent collection of public spaces, no individual buyers ... feature
    // the artwork"). They are the calendar's permanent_collection entries, nearest first; each card shows the
    // collection's own print (its photograph on our site; the Heckscher's from the museum's guide), or the
    // entry's cover picture once it has one. MSK Bergen is left out: a cancer treatment center, not a gallery.
    const AR_COLLECTION_ART = {
      "on-this-site-collection-south-street-seaport-museum": ["https://nativelongisland.com/wp-content/uploads/2017/01/circassian-site5I5A4697-Edit-WEB.jpg", "Circassian Site (2017)"],
      "on-this-site-collection-stephen-talkhouse": ["https://nativelongisland.com/wp-content/uploads/2017/03/5I5A8259.jpg", "Stephen Talkhouse Path (2016)"],
      "on-this-site-collection-heckscher-museum-of-art": ["https://assets.bloombergconnects.org/s3/docent/23cf8b9b-1f35-4640-b3c8-e914ab87ce74.jpeg", "Weeckatuck"],
      "on-this-site-collection-mead-art-museum": ["https://nativelongisland.com/wp-content/uploads/2016/12/5I5A6568-Edit.jpg", "Ayeuonganit Wampum Ayimꝏup – Here, Wampum Was Made (2016)"],
      "on-this-site-collection-wright-museum-of-art": ["https://nativelongisland.com/wp-content/uploads/2016/12/5I5A6568-Edit.jpg", "Ayeuonganit Wampum Ayimꝏup – Here, Wampum Was Made (2016)"],
      "on-this-site-collection-canoe-place-inn": ["https://nativelongisland.com/wp-content/uploads/2017/01/circassian-site5I5A4697-Edit-WEB.jpg", "Circassian Site (2017)"]
    };
    const AR_COLLECTION_SKIP = new Set(["on-this-site-collection-memorial-sloan-kettering-bergen"]);

    function arExhibitPoint(entry) {
      const center = Array.isArray(entry?.center) ? entry.center
        : entry?.geojson?.type === "Point" ? entry.geojson.coordinates : null;
      const lng = Number(center?.[0]);
      const lat = Number(center?.[1]);
      return Number.isFinite(lat) && Number.isFinite(lng) ? { lat, lng } : null;
    }

    function arCollectionCards(here) {
      return (state.exhibits || [])
        .filter(entry => entry.event_type === "permanent_collection" && entry.summary && !AR_COLLECTION_SKIP.has(entry.slug))
        .map(entry => {
          const point = arExhibitPoint(entry);
          const km = point && here ? arDistanceKm(here, point) : NaN;
          const [art, work] = AR_COLLECTION_ART[entry.slug] || [];
          const venue = arText(entry.venue);
          const venueParts = venue.split(", ");
          const address = arText(entry.address_label).split(", ").filter(part => !venueParts.includes(part)).join(", ");
          const away = !Number.isFinite(km) ? ""
            : km < 1 ? "Less than a kilometre from you."
            : km < 10 ? `About ${km.toFixed(1)} km (${(km / 1.609).toFixed(1)} miles) from you.`
            : `About ${Math.round(km)} km (${Math.round(km / 1.609)} miles) from you.`;
          return {
            km,
            item: {
              id: `far-collection-${entry.slug || entry.id}`, layer: "archival", kind: "note", placement: "discover",
              title: arText(entry.title),
              caption: arText(entry.summary),
              more: [
                [venue, address].filter(Boolean).join(", "),
                away
              ].filter(Boolean).join("\n\n"),
              credit: work ? `Jeremy Dennis, ${work}, On This Site` : "On This Site",
              image: arAssetUrl(entry.cover_image) || art || undefined
            }
          };
        })
        .sort((a, b) => (Number.isFinite(a.km) ? a.km : Infinity) - (Number.isFinite(b.km) ? b.km : Infinity))
        .map(entry => entry.item);
    }

    // The calendar's dated exhibitions still on view or coming up, longest-running first, in one card.
    function arOnViewCards(now = new Date()) {
      const today = arDayKey(now);
      const shows = (state.exhibits || [])
        .filter(entry => entry.event_type === "exhibit" && !(entry.is_permanent || entry.on_view_status === "permanent"))
        .map(entry => ({
          entry,
          start: String(entry.start_datetime || entry.start_date || "").slice(0, 10),
          end: String(entry.end_datetime || entry.end_date || "").slice(0, 10)
        }))
        .filter(show => /^\d{4}-\d{2}-\d{2}$/.test(show.end) && show.end >= today)
        .sort((a, b) => b.end.localeCompare(a.end))
        .slice(0, 6);
      if (!shows.length) return [];
      const line = show => {
        const when = show.start && show.start > today
          ? `${arDateLabel(show.start)} to ${arDateLabel(show.end)}`
          : `until ${arDateLabel(show.end)}`;
        return `${arText(show.entry.title)}, at ${arText(show.entry.venue || show.entry.address_label)}, ${when}.`;
      };
      const pictured = shows.find(show => show.entry.cover_image);
      return [{
        id: "far-on-view", layer: "archival", kind: "note", placement: "discover",
        title: "Native art exhibitions to see",
        caption: shows.slice(0, 3).map(line).join("\n\n"),
        more: [...shows.slice(3).map(line), "Check the venue's days and hours before you go."].join("\n\n"),
        credit: pictured ? arText(pictured.entry.title) : "On This Site",
        image: pictured ? arAssetUrl(pictured.entry.cover_image) : undefined
      }];
    }

    // The portal far from Long Island (the app's doorway): places whose photographs it wraps
    // round the visitor, each with one line from its own entry. Whale's Fin's photo is a panorama.
    const AR_PORTAL_PLACES = [
      ["whales-fin", "A Shinnecock sacred and cultural place near Shinnecock Inlet, remembered through whaling and whales coming ashore."],
      ["shinnecock-indian-reservation", "A continuing Shinnecock homeland: government, culture, family life, worship, art and the annual powwow."],
      ["conscience-point", "Shinnecock homeland harbor and marsh, long before English settlers landed here in 1640."],
      ["shinnecock-powwow-grounds", "Every Labor Day weekend the Shinnecock Powwow opens here to the public."],
      ["shinnecock-nation-cultural-center-and-museum", "A Shinnecock-owned and operated museum of Shinnecock and Eastern Woodland history, culture and art."],
      ["mas-house", "A Native-led arts organization and community space on the Shinnecock Indian Reservation."],
      ["shinnecock-oyster-project", "Shinnecock maritime knowledge and shellfish restoration in Shinnecock Bay."],
      ["messemennuck", "Peconic Bay, tied to alewife fishing and the western bounds of Shinnecock territory."],
      ["unkechaug-indian-reservation", "The Poospatuck Reservation in Mastic, a continuing Unkechaug homeland."],
      ["squassux-landing", "The Carmans River mouth, tied to Unkechaug history, clay beds and pottery."],
      ["pattersquash-island", "An island in Narrow Bay, between Mastic Beach and Fire Island, within Unkechaug homelands."],
      ["raconkamuck", "Lake Ronkonkoma: its name is interpreted as a boundary or fence fishing-place."]
    ];

    function arPortalPlaces() {
      return AR_PORTAL_PLACES.map(([slug, text]) => {
        const site = (state.sites || []).find(item => item.slug === slug);
        const image = site && !arSensitiveSite(site) ? site.listing_image_url || "" : "";
        return image ? { title: arText(site.title), text, image } : null;
      }).filter(Boolean);
    }

    // Anywhere, in this order: the "You are here" pin with the ancestral land you
    // are on (or the nearest one); three teachings for everyone; that land's own
    // teachings and photos; then what is around you (Native place names,
    // neighbouring homelands, land history where you stand, people, finds and
    // words); and last, the nearby sites as signs in the sky, the reason to go and
    // visit. The app shows bubbles in list order; sky_after tells it how many to
    // open before the signs rise. landPages and sitePages: the pages of the lands
    // and of the place names and nearby sites, fetched by openRegionAr; an opened
    // card reads more from them than the floating card shows.
    // preferLand: the slug of the ancestral land chosen to lead the scene, when several overlap.
    function regionArScene(here, random = Math.random, landPages = {}, sitePages = {}, preferLand = "") {
      const entries = arLandEntries();
      const nyc = Boolean(here) && arInsideGeometry(here, AR_NYC.boundary);
      const essentials = nyc ? AR_NYC.essentials.map(learning => arLearning(learning, "nyc"))
        : AR_LEARNINGS.essentials.map(learning => arLearning(learning, "all"));
      if (!here) {
        // Without a location: the essentials, then a few ancestral lands to learn about.
        const lands = arShuffled(entries.filter(entry => entry.isAncestralLand && AR_LEARNINGS.lands[entry.slug]), random).slice(0, 3);
        const learned = lands.flatMap(entry => AR_LEARNINGS.lands[entry.slug].slice(0, 2)
          .map(learning => arLearning(learning, entry.slug)));
        return arScene("Around you", [...essentials, ...learned, ...arPickWords(AR_WORDS, random).map(word => arWordCard(word, random))], random, null, true);
      }
      if (!nyc && arFarFromMap(here, entries)) return arFarScene(here);
      const homelands = arHomelands(here, entries)
        .sort((a, b) => (b.entry.slug === preferLand) - (a.entry.slug === preferLand));
      // In the city but on no mapped land (Manhattan, the Bronx, Staten Island): Lenapehoking leads.
      const cityHere = nyc && (!homelands[0] || Boolean(homelands[0].near));
      const own = [];
      const around = [];
      homelands.forEach(({ entry, near }, index) => {
        const learnings = AR_LEARNINGS.lands[entry.slug] || [];
        const page = landPages[entry.slug];
        if (!learnings.length) {
          // A land without its own teachings yet: its land-history cards and page.
          const [welcome, ...more] = arLandClips(entry);
          (index === 0 ? own : around).push(...(index === 0 ? [] : [{ ...welcome, image: arSiteImage(entry.siteId) || undefined }]), ...more, ...arLandPageItems(entry, page));
          return;
        }
        const photos = arLandPageItems(entry, page, false);
        // The land you are on is told in full; a second, overlapping land by its first three.
        if (index === 0) own.push(...arInterleave(learnings.map(learning => arLearning(learning, entry.slug)), photos, 3));
        else around.push(...learnings.slice(0, 3).map(learning => arLearning(learning, entry.slug)));
      });
      // Where you stand is told once: not again as a nearby sign.
      const landHere = arLandHere(here, entries);
      const homelandSites = new Set([...homelands.map(({ entry }) => Number(entry.siteId)), ...landHere.map(item => item.site_id)]);
      const nearby = arNearbySites(here, homelandSites);
      const island = (state.sites || []).find(site => site.slug === AR_ISLAND_SLUG && site.summary);
      around.push(...landHere, ...arPlaceNames(here, new Set(nearby.map(({ site }) => site.slug)), sitePages), ...arNeighbours(here, homelands, entries));
      if (island && !cityHere) {
        // The page's plain opening reads better on the card than the summary's list of spellings.
        const plain = arSiteMore(sitePages[island.slug]).split("\n\n")[0];
        const caption = plain || arText(island.summary);
        around.push({
          id: `island-${island.slug}`, layer: "archival", kind: "note", placement: "discover",
          title: `${arText(island.title).replace(/\s*\(.*\)$/, "")} is one of the Native names recorded for Long Island`, caption,
          more: arMoreThan(caption, [arText(island.summary), arSiteMore(sitePages[island.slug], caption)]), credit: "On This Site"
        });
      }
      // Photo stories and plant IDs found close by, at their spots.
      const close = (lat, lng) => lat != null && lng != null && arDistanceKm(here, { lat: Number(lat), lng: Number(lng) }) <= AR_FIND_KM;
      const words = arPickWords(AR_WORDS, random);
      const others = [
        ...arPeople(here, AR_PEOPLE_KM, AR_PEOPLE, here, words, random),
        ...arFinds(
          (state.mapStories || []).filter(story => story.photo && arShared(story) && close(story.latitude, story.longitude)),
          (state.plantObservations || []).filter(plant => arShared(plant) && close(plant.observation_latitude, plant.observation_longitude)),
          here
        ).sort((a, b) => a.distance_m - b.distance_m).slice(0, AR_FINDS),
        ...words.map(word => arWordCard(word, random))
      ];
      // Signs in the sky, each in its site's real direction: name, distance and one line
      // (sky, brief); opening one reads the full summary. Older apps show bubbles.
      const signs = nearby.map(({ site, km }) => arToward({
        id: `place-${site.slug}`, layer: "archival", kind: "note", placement: "discover",
        title: `Nearby: ${arText(site.title)}`,
        caption: `${arText(site.summary)}\n\n${arKm(km)} from you, in the direction of this sign.`,
        more: arSiteMore(sitePages[site.slug], site.summary),
        credit: "On This Site", image: site.listing_image_url || site.listing_image_thumb_url,
        sky: true, name: arText(site.title), brief: arBrief(site.summary)
      }, here, { lng: Number(site.center[0]), lat: Number(site.center[1]) }));
      // First of all: a red pin at your spot, saying whose land it is. Walk up to it (or
      // tap it) and it tells the land; opening it adds why it matters and what is near.
      const first = homelands[0];
      const nearest = nearby.slice(0, AR_HERE_NEARBY).map(({ site, km }) => `${arText(site.title)} · ${arKm(km)}`);
      const landTitle = first ? arText(first.entry.title) : "";
      // No land within 10 km: off the island (the Connecticut shore, Westchester, the water).
      const landLine = !first ? "Near Long Island (Paumanok)"
        : first.near ? `Near ${landTitle} · ${arKm(first.near.km)}` : `On ${landTitle}`;
      const hereItem = cityHere ? {
        id: "here", layer: "archival", kind: "here", placement: "discover",
        title: AR_NYC.here.title, land: AR_NYC.here.land, nearby: nearest,
        caption: AR_NYC.here.caption,
        more: [AR_NYC.here.more, nearest.length ? `Nearby:\n${nearest.join("\n")}` : ""].filter(Boolean).join("\n\n"),
        credit: AR_NYC.here.credit
      } : {
        id: "here", layer: "archival", kind: "here", placement: "discover",
        title: !first ? "You are near Long Island (Paumanok)" : first.near ? `Near ${landTitle}` : `You are on ${landTitle}`,
        land: landLine, nearby: nearest,
        caption: first ? arText(first.entry.description) : "Every town on Long Island sits within Native homelands.",
        more: [first ? arText(landPages[first.entry.slug]?.why_this_matters) : "",
          nearest.length ? `Nearby:\n${nearest.join("\n")}` : ""].filter(Boolean).join("\n\n"),
        credit: first ? `On This Site, ${landTitle}` : "On This Site",
        image: first ? arSiteImage(first.entry.siteId) || undefined : undefined
      };
      // Before the signs, the invitation to share, left on the land you are on (or the
      // nearest place), with the notes from there and from the places nearest you.
      const joinSite = first ? { slug: first.entry.slug, title: landTitle } : nearby[0] && { slug: nearby[0].site.slug, title: arText(nearby[0].site.title) };
      const visitors = joinSite ? [arVisitors(joinSite.slug, joinSite.title,
        [joinSite.slug, ...nearby.slice(0, AR_HERE_NEARBY).map(({ site }) => site.slug)])] : [];
      // The city's "Did you know?" teachings: those within AR_NYC_NEAR_KM first, nearest first, then
      // the land you stand on (Brooklyn and Queens lands keep their own), then the rest in order.
      const cityNear = [];
      const cityRest = [];
      if (nyc) {
        AR_NYC.didYouKnow
          .map(learning => ({ learning, km: learning.at ? arDistanceKm(here, { lng: learning.at[0], lat: learning.at[1] }) : Infinity }))
          .forEach(item => (item.km <= AR_NYC_NEAR_KM ? cityNear : cityRest).push(item));
        cityNear.sort((a, b) => a.km - b.km);
      }
      const city = list => list.map(({ learning }) => arLearning(learning, "nyc"));
      const ordered = [...essentials, ...city(cityNear), ...(cityHere ? city(cityRest) : []), ...own, ...(cityHere ? [] : city(cityRest)),
        ...arInterleave(arShuffled(around, random), arShuffled(others, random))]
        .slice(0, AR_MAX_ITEMS - 1 - visitors.length - signs.length);
      const scene = arScene("Around you", [hereItem, ...ordered, ...visitors, ...signs], random, here, true);
      // The signs rise once this many bubbles (those that float up anywhere) are open.
      scene.sky_after = ordered.filter(item => !Number.isFinite(item.bearing_deg) && !item.spot).length;
      // AR's Story on the land you stand on: its own page's story ("I am on <land>.", then the
      // overview), as a site's AR tells the site's. None off a land (near one, or in the city).
      const landPage = first && !first.near && !cityHere ? landPages[first.entry.slug] : null;
      const landStory = landPage ? ctx.storyNarrative?.({ ...landPage, title: landPage.title || first.entry.title }) : null;
      if (landStory?.text) scene.story = { title: landTitle, slug: first.entry.slug, lead: landStory.lead || "", text: landStory.text };
      return scene;
    }

    function arAsset(id) {
      return id ? `${DIRECTUS}/assets/${encodeURIComponent(id)}?width=1200&quality=80` : "";
    }

    // At a site: its story and photo, its land history, the people tied to
    // it, and what the community has shared there (photo stories, plant
    // finds, notes).
    function siteArScene(site, detail = null, random = Math.random) {
      const page = { ...site, ...(detail || {}) };
      const slug = site.slug;
      // A people's name in AR without an older title's plural "s" ("Welcome to Secatogue").
      const title = arNutapName(arText(page.title));
      const centre = Array.isArray(site.center) ? { lng: Number(site.center[0]), lat: Number(site.center[1]) } : null;
      const featured = page.listing_image_url || page.listing_image_thumb_url || "";
      // First of all, the place's welcome: the red pin just ahead, like the land's
      // on the home AR, opened by walking up to it (or tapping it).
      const welcome = {
        id: `site-${slug}`, layer: "archival", kind: "here", placement: "discover",
        title: `Welcome to ${title}`, land: title, nearby: [],
        caption: arReading(page.introduction_content) || arText(page.summary),
        more: page.why_this_matters ? `Why this place matters: ${arText(page.why_this_matters)}` : "",
        credit: "On This Site", image: featured
      };
      const items = [];
      // Photos from the page with their captions, captioned ones first.
      const paragraphs = AR_SECTIONS.flatMap(([field]) => arReading(page[field], 100000).split("\n\n")).filter(text => text.length >= 80);
      const seen = new Set([featured]);
      AR_SECTIONS.flatMap(([field, label]) => arPhotos(page[field], label))
        .filter(photo => !seen.has(photo.src) && seen.add(photo.src))
        .sort((a, b) => Boolean(b.caption) - Boolean(a.caption))
        .slice(0, AR_PHOTOS)
        .forEach((photo, index) => items.push({
          id: `photo-${slug}-${index}`, layer: "archival", kind: "note", placement: "discover",
          title: photo.caption ? arCaptionTitle(photo.caption) : `A photo from the ${photo.section.toLowerCase()} of ${title}`,
          // The caption, the page's passage about it, and a classroom looking prompt.
          caption: [photo.caption, photo.context || (photo.caption ? arRelatedPassage(photo.caption, paragraphs) : ""),
            "Look closely: What do you notice? What do you wonder?"].filter(Boolean).join("\n\n"),
          credit: `From "${photo.section}" on the On This Site page for ${title}`, image: photo.src
        }));
      // Short readings from the rest of the page.
      AR_SECTIONS.slice(1)
        .map(([field, label]) => ({ label, text: arReading(page[field]) }))
        .filter(reading => reading.text.length >= 120)
        .slice(0, AR_READINGS)
        .forEach(reading => items.push({
          id: `reading-${slug}-${reading.label.toLowerCase().replace(/[^a-z]+/g, "-")}`, layer: "archival", kind: "note", placement: "discover",
          title: reading.label, caption: reading.text, credit: `From the On This Site page on ${title}`
        }));
      const land = arLandEntries().find(entry => entry.slug === slug);
      const extras = land ? arLandClips(land, "site-") : [];
      const here = arUserLocation();
      const words = arPickWords(AR_WORDS, random);
      const people = centre ? arPeople(centre, 2, 3, here, words, random) : [];
      extras.push(...arFinds(
        (state.mapStories || []).filter(story => story.attached_site_slug === slug && story.photo && arShared(story)).slice(-4),
        (state.plantObservations || []).filter(plant => plant.site_slug === slug && arShared(plant)),
        here
      ).slice(0, 7));
      // In order: the welcome, the people tied to the place, the page's photos and
      // readings with one of the rest after every two, words to learn, and last
      // what visitors have shared here, with an invitation to add yours.
      const scene = arScene(title, [welcome, ...people, ...arInterleave(items, arShuffled(extras, random)),
        ...words.map(word => arWordCard(word, random)), arVisitors(slug, title)], random, here, true);
      // The selfie's place tag starts on this place ("Ma's House nutap").
      scene.nutap_first = title;
      // AR's Story mode: the place's story to read aloud or show in the video, the same words
      // as the page's AR story (built from the live page by the app page; none offline).
      const story = ctx.storyNarrative?.(page);
      if (story?.text) scene.story = { title, slug, lead: story.lead || "", text: story.text };
      return scene;
    }

    // "Visitor experiences": the notes and photos people left on a place's page
    // (in AR or on the map), newest first, and an invitation to join in. The app
    // lists them on the opened card and opens the place's Community Notes to add
    // one, with the AR photo just taken if there is one. `slugs` adds nearby
    // places' notes; the note is left on `slug`.
    function arVisitors(slug, title, slugs = [slug]) {
      const names = new Map((state.sites || []).map(site => [site.slug, arText(site.title)]));
      const visits = (state.publicComments || [])
        .filter(comment => slugs.includes(comment.site_slug) && String(comment.source_type || "site") === "site"
          && !comment.parent_comment && (comment.comment || comment.comment_image))
        .sort((a, b) => String(b.created_at || "").localeCompare(String(a.created_at || "")))
        .slice(0, AR_VISITS)
        .map(comment => ({
          author: arText(comment.author_name) || "A visitor",
          text: arText(comment.comment),
          date: comment.created_at ? new Date(comment.created_at).toLocaleDateString() : "",
          place: comment.site_slug === slug ? "" : names.get(comment.site_slug) || "",
          image: arAsset(comment.comment_image)
        }));
      const count = visits.length;
      return {
        id: `visitors-${slug}`, layer: "family", kind: "visitors", placement: "discover",
        title: `Visitor experiences at ${title}`,
        caption: count
          ? `${count === 1 ? "One visitor post" : `${count} visitor posts`} so far. See what people noticed here, then add yours: a note, a memory, a question or a photo of what you notice.`
          : "No one has shared here yet. Be the first: a note, a memory, a question or a photo of what you notice.",
        // Older apps show the notes as text.
        more: visits.map(visit => `“${visit.text || "A photo"}” (${visit.author}${visit.place ? `, at ${visit.place}` : ""}${visit.date ? `, ${visit.date}` : ""})`).join("\n\n"),
        visits, join: slug, join_title: title,
        credit: "Community Notes on On This Site",
        image: visits.find(visit => visit.image)?.image || undefined
      };
    }

    // Phones that can't run full AR get the camera with the bubbles over it,
    // in apps that have that mode.
    // In the Android app the question goes to Google's AR service and holds the page meanwhile, and the site
    // AR button asks at every look. A phone that can run AR goes on being able to: a yes is asked for once.
    let androidArSupported = false;
    function arSupported() {
      if (iosAr()) return Boolean(iosAr().supported);
      const app = window.AndroidApp;
      return androidArSupported ||= Boolean(app?.openArNearby) && (!app.isArSupported || app.isArSupported() || Boolean(app.hasArCameraMode?.()));
    }

    // ---- Photos placed in AR (ar_photo_anchors) ----
    // An admin holds a photo up where it was taken and anchors it with an ARCore Cloud Anchor;
    // every phone with full AR nearby finds the same anchor and shows the photo in that spot.
    // The admin's drawer offers the photos in the Directus folder "On This Site AR / Ma's House".
    const AR_PHOTO_RADIUS_M = 400;
    const AR_PHOTO_FOLDER = "d634266f-c76e-445c-89aa-cbf168bb90cd";
    const AR_PHOTO_SITE = "mas-house";
    const AR_PHOTO_ASSETS_MAX = 400;

    function arPhotoImage(id, query = "") {
      return id ? `${DIRECTUS}/assets/${encodeURIComponent(id)}${query}` : "";
    }

    async function arPhotoAnchors(here) {
      if (!here) return [];
      const dLat = AR_PHOTO_RADIUS_M / 111320;
      const dLng = AR_PHOTO_RADIUS_M / (111320 * Math.max(0.2, Math.cos(here.lat * Math.PI / 180)));
      const params = new URLSearchParams({
        limit: "40",
        fields: "id,title,caption,credit,date_label,image,width_m,height_m,cloud_anchor_id,latitude,longitude",
        "filter[status][_eq]": "published",
        "filter[cloud_anchor_id][_nnull]": "true",
        "filter[latitude][_between]": `${here.lat - dLat},${here.lat + dLat}`,
        "filter[longitude][_between]": `${here.lng - dLng},${here.lng + dLng}`
      });
      const response = await fetch(`${DIRECTUS}/items/ar_photo_anchors?${params}`, { cache: "no-store" });
      if (!response.ok) return [];
      const rows = (await response.json()).data || [];
      return rows.filter(row => row.image && row.cloud_anchor_id).map(row => ({
        id: String(row.id),
        cloud_anchor_id: row.cloud_anchor_id,
        image: arPhotoImage(row.image),
        title: arText(row.title),
        caption: arText(row.caption),
        credit: arText(row.credit),
        date_label: arText(row.date_label),
        width_m: Number(row.width_m) || 1,
        height_m: Number(row.height_m) || 0.75
      }));
    }

    // The admin's drawer: the folder's photos, newest first (listed with the admin's own session).
    async function arAdminPhotos() {
      const token = await ctx.adminSession?.();
      if (!token) return [];
      const params = new URLSearchParams({
        limit: String(AR_PHOTO_ASSETS_MAX),
        sort: "-uploaded_on",
        fields: "id,title,width,height,description",
        "filter[folder][_eq]": AR_PHOTO_FOLDER,
        "filter[type][_starts_with]": "image/"
      });
      const response = await fetch(`${DIRECTUS}/files?${params}`, { headers: { Authorization: `Bearer ${token}` }, cache: "no-store" });
      if (!response.ok) return [];
      // Kept short (the scene goes to the app through a size-limited bridge): the app makes
      // each photo's address from the assets base and its id.
      return ((await response.json()).data || []).map(file => ({
        id: file.id,
        title: arText(file.title).slice(0, 120),
        w: Number(file.width) || 0,
        h: Number(file.height) || 0
      }));
    }

    async function withPlacedPhotos(scene) {
      const here = arUserLocation();
      const [photos, adminPhotos] = await Promise.all([
        arPhotoAnchors(here).catch(() => []),
        ctx.isAdmin?.() ? arAdminPhotos().catch(() => []) : Promise.resolve(null)
      ]);
      const out = { ...scene };
      if (photos.length) out.photo_anchors = photos;
      if (adminPhotos) out.admin = { site_slug: AR_PHOTO_SITE, assets_base: `${DIRECTUS}/assets/`, photos: adminPhotos };
      return out;
    }

    // The app saves a photo it placed (or removes one) through here, so the admin's own
    // session writes it; the answer goes back to the AR screen.
    window.NLI_AR_PHOTO_SAVE = async (request = {}) => {
      const reply = result => window.AndroidApp?.arPhotoSaved?.(androidBridgeToken(), JSON.stringify({ request_id: request.request_id || "", ...result }));
      try {
        if (!ctx.isAdmin?.()) throw new Error("Only an admin can place photos for everyone.");
        const token = await ctx.adminSession?.();
        if (!token) throw new Error("Log in again to place photos.");
        const headers = { Authorization: `Bearer ${token}`, "Content-Type": "application/json" };
        if (request.action === "hide") {
          const response = await fetch(`${DIRECTUS}/items/ar_photo_anchors/${encodeURIComponent(request.id)}`, { method: "PATCH", headers, body: JSON.stringify({ status: "hidden" }) });
          if (!response.ok) throw new Error(`The photo could not be removed (${response.status}).`);
          reply({ ok: true, id: String(request.id), action: "hide" });
          return true;
        }
        const ttl = Math.max(1, Math.min(365, Number(request.ttl_days) || 365));
        const body = {
          status: "published",
          title: String(request.title || "").slice(0, 250),
          caption: String(request.caption || "").slice(0, 2000),
          credit: String(request.credit || "").slice(0, 250),
          date_label: String(request.date_label || "").slice(0, 120),
          image: request.image_id,
          width_m: Number(request.width_m) || 1,
          height_m: Number(request.height_m) || 0.75,
          cloud_anchor_id: request.cloud_anchor_id,
          anchor_ttl_days: ttl,
          anchor_expires_at: new Date(Date.now() + ttl * 86400000).toISOString(),
          latitude: Number.isFinite(request.latitude) ? request.latitude : null,
          longitude: Number.isFinite(request.longitude) ? request.longitude : null,
          location_accuracy_m: Number.isFinite(request.accuracy_m) ? request.accuracy_m : null,
          heading_deg: Number.isFinite(request.heading_deg) ? request.heading_deg : null,
          site_slug: request.site_slug || AR_PHOTO_SITE
        };
        if (!body.image || !body.cloud_anchor_id) throw new Error("The photo or its anchor is missing.");
        const response = await fetch(`${DIRECTUS}/items/ar_photo_anchors`, { method: "POST", headers, body: JSON.stringify(body) });
        if (!response.ok) throw new Error(`The photo could not be saved (${response.status}).`);
        const saved = (await response.json()).data || {};
        reply({ ok: true, id: String(saved.id || ""), action: "create" });
      } catch (error) {
        reply({ ok: false, error: String(error?.message || error) });
      }
      return true;
    };

    async function openArBubbles(scene) {
      // Shooting arrows with a bow is for visitors who are logged in. The selfie's place
      // tag ("Ma's House nutap") offers the places here, the first shown (arNutapPlaces).
      // story_video_map: this page can take an AR story video for the map (NLI_AR_STORY.video).
      // monument_events: the events page's events, for the Shinnecock monument's screens.
      let monumentEvents = [];
      try { monumentEvents = ctx.monumentEvents?.() || []; } catch (error) { monumentEvents = []; }
      if (iosAr()) {
        // Placed photos need ARCore Cloud Anchors, which the iOS app doesn't resolve yet.
        const ios = { ...scene, signed_in: Boolean(ctx.state?.profile), nutap: arNutapPlaces(scene),
          story_video_map: Boolean(window.NLI_AR_STORY?.video), monument_events: monumentEvents };
        return iosAr().open(JSON.stringify(ios)).catch(error => ctx.showBanner?.(String(error?.message || "AR could not open.")));
      }
      // pieces: the stickers, flags and models this visitor has ("all", or their ids; everyone starts with none).
      // reward_wigwam: the little wigwam they found on the map, theirs to set down until they have been inside ({shells,
      // purple}). An app from before 2026-12-24 shows every piece.
      const full = { ...(await withPlacedPhotos(scene).catch(() => scene)), signed_in: Boolean(ctx.state?.profile),
        pieces: ctx.arPieces?.() || [], reward_wigwam: ctx.arWigwam?.() || undefined,
        nutap: arNutapPlaces(scene), story_video_map: Boolean(window.NLI_AR_STORY?.video), monument_events: monumentEvents };
      window.AndroidApp.openArNearby(androidBridgeToken(), JSON.stringify(full));
    }

    async function openRegionAr(preferLand = "") {
      if (!arUserLocation()) await requestUserLocation({ silent: true }).catch(() => null);
      const here = arUserLocation();
      if (!here) return openArBubbles(regionArScene(null));
      // The place names, nearby sites and island name the scene will show, whose pages
      // give their opened cards more to read; fetched alongside the land pages.
      const slugs = regionArScene(here, Math.random, {}, {}, preferLand).items
        .map(item => (item.id.match(/^(?:placename|place|island)-(.+)$/) || [])[1]).filter(Boolean);
      const [landPages, sitePages] = await Promise.all([arLandPages(here), arSitePages(slugs)]);
      openArBubbles(regionArScene(here, Math.random, landPages, sitePages, preferLand));
    }

    // Pages of the given sites (from the bundle when offline; else in one request),
    // with what an opened card reads: why it matters and the opening sections.
    async function arSitePages(slugs) {
      const pages = {};
      if (!slugs.length) return pages;
      const sites = slugs.map(slug => (state.sites || []).find(item => item.slug === slug) || { slug });
      const load = ctx.siteDetail
        ? Promise.all(sites.map(site => Promise.resolve().then(() => ctx.siteDetail(site)).catch(() => null)
          .then(page => { if (page) pages[site.slug] = page; })))
        : fetch(`${DIRECTUS}/items/sites?limit=-1&filter[publication_status][_eq]=published&filter[slug][_in]=${slugs.map(encodeURIComponent).join(",")}&fields=slug,why_this_matters,${AR_MORE_SECTIONS.join(",")}`)
          .then(response => response.ok ? response.json() : { data: [] })
          .then(json => (json.data || []).forEach(page => { pages[page.slug] = page; }))
          .catch(() => null);
      await Promise.race([load, new Promise(resolve => window.setTimeout(resolve, 2500))]);
      return pages;
    }

    // The pages of the ancestral land around you (from the bundle when
    // offline). AR waits for them only briefly.
    async function arLandPages(here) {
      const pages = {};
      await Promise.all(arHomelands(here, arLandEntries()).map(async ({ entry }) => {
        const site = (state.sites || []).find(item => Number(item.id) === Number(entry.siteId) || item.slug === entry.slug) || { id: entry.siteId, slug: entry.slug };
        const load = Promise.resolve().then(() => ctx.siteDetail ? ctx.siteDetail(site) : arSiteDetail(site.slug)).catch(() => null);
        pages[entry.slug] = await Promise.race([load, new Promise(resolve => window.setTimeout(() => resolve(null), 2500))]);
      }));
      return pages;
    }

    // Burial grounds and sensitive places never become bubbles, here or as
    // a site's own AR.
    function arSensitiveSite(site) {
      return /sensitive|burial|grave|cemetery/i.test(site?.site_type || "") || /cemetery|burial/i.test(site?.title || "");
    }

    function nearSite(site, here = arUserLocation()) {
      if (!here || !Array.isArray(site?.center)) return false;
      if (arDistanceKm(here, { lng: Number(site.center[0]), lat: Number(site.center[1]) }) <= SITE_AR_KM) return true;
      const land = arLandEntries().find(entry => entry.slug === site.slug);
      return Boolean(land && arInsideGeometry(here, arEntryGeometry(land)));
    }

    // The AR button beside a site panel's close button, shown to visitors
    // standing at that site. The panel's buttons (AR, the app's navigate
    // arrow, close) sit together in one group.
    let siteArButton = null;
    let siteArLocatedAt = 0;
    function syncSiteArButton() {
      const close = document.getElementById("close-detail");
      if (!close || !arSupported()) return;
      if (!siteArButton) {
        const actions = document.createElement("span");
        actions.className = "detail-head-actions";
        close.replaceWith(actions);
        siteArButton = document.createElement("button");
        siteArButton.type = "button";
        siteArButton.className = "site-ar-button";
        // The same cube and label as the AR button on the map.
        siteArButton.innerHTML = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 3 4 7.5v9L12 21l8-4.5v-9L12 3Z"></path><path d="M4 7.5 12 12l8-4.5"></path><path d="M12 12v9"></path></svg><span class="mobile-ar-label" aria-hidden="true">AR</span>';
        siteArButton.setAttribute("aria-label", "See this site's stories around you in AR");
        siteArButton.hidden = true;
        siteArButton.addEventListener("click", async () => {
          const site = state.selectedSite;
          if (!site?.slug || siteArButton.disabled) return;
          siteArButton.disabled = true;
          try {
            openArBubbles(siteArScene(site, ctx.siteDetail ? await ctx.siteDetail(site).catch(() => null) : await arSiteDetail(site.slug)));
          } finally {
            siteArButton.disabled = false;
          }
        });
        actions.append(siteArButton, close);
      }
      // The app adds its navigate arrow beside close; keep it in the group.
      const navigate = close.closest(".detail-head")?.querySelector(":scope > .nli-listing-top-navigation");
      if (navigate) close.before(navigate);
      const site = state.selectedSite;
      const open = document.getElementById("detail")?.classList.contains("open");
      // One look at where the visitor is serves both questions below: in the Android app each look asks the
      // phone's location service and holds the page meanwhile.
      const here = open && site?.slug ? arUserLocation() : null;
      // Without a recent location the button can't tell you're here: ask
      // quietly, only when location is already allowed, at most once a minute.
      if (open && site?.slug && !here && window.AndroidApp?.hasLocationPermission?.()
        && Date.now() - siteArLocatedAt > 60000) {
        siteArLocatedAt = Date.now();
        requestUserLocation({ silent: true }).then(found => found && syncSiteArButton()).catch(() => {});
      }
      siteArButton.hidden = !(open && site?.slug && !arSensitiveSite(site) && nearSite(site, here));
    }

    // Near a site (within a mile, or inside its shape) its own AR is offered beside
    // the AR of each ancestral land you are standing on.
    const AR_CHOICE_SITE_KM = 1.609;
    const AR_CHOICE_SITES = 3;
    const AR_CHOICE_RIGHT_HERE_KM = 0.1;

    function arSiteGeometry(site) {
      const shape = site?.displayGeometry || site?.geojson || null;
      if (typeof shape !== "string") return shape;
      try {
        return JSON.parse(shape);
      } catch {
        return null;
      }
    }

    // The places AR can open for here, nearest first (place names are left to the
    // land's own AR): sites within 100 m, then the areas you are inside, then each
    // ancestral land you are on (or the land around you when you are on none), then
    // the sites farther off.
    function arPlaceChoices(here) {
      const entries = arLandEntries();
      const lands = entries.filter(entry => entry.isAncestralLand && arInsideGeometry(here, arEntryGeometry(entry)));
      // Ancestral lands are offered as lands; town-wide land-claim histories are not places to stand.
      const skip = new Set(entries.filter(entry => entry.isAncestralLand || entry.modeOnly).map(entry => Number(entry.siteId)));
      const sites = (state.sites || [])
        .filter(site => site.slug && Array.isArray(site.center) && site.summary && site.site_type !== "placename"
          && site.slug !== AR_ISLAND_SLUG && !arSensitiveSite(site) && !skip.has(Number(site.id)))
        .map(site => ({ site, inside: arInsideGeometry(here, arSiteGeometry(site)),
          km: arDistanceKm(here, { lng: Number(site.center[0]), lat: Number(site.center[1]) }) }))
        .filter(choice => choice.inside || choice.km <= AR_CHOICE_SITE_KM)
        .sort((a, b) => a.km - b.km);
      const nearby = sites.filter(choice => !choice.inside).slice(0, AR_CHOICE_SITES);
      const areas = sites.filter(choice => choice.inside);
      const rightHere = choice => choice.km <= AR_CHOICE_RIGHT_HERE_KM;
      const offer = ({ site, inside, km }) => ({ kind: "site", site, title: arNutapName(arText(site.title)),
        note: inside ? "You are inside this place · its own stories" : `${arKm(km)} away · the stories of this place` });
      const homes = lands.length
        ? lands.map(entry => ({ kind: "land", land: entry.slug, title: arNutapName(arText(entry.title)), note: "The ancestral land you are on · its history around you" }))
        : [{ kind: "land", land: "", title: "Around you", note: "The ancestral land, people and places near you" }];
      return [
        ...[...nearby, ...areas].filter(rightHere).sort((a, b) => a.km - b.km).map(offer),
        ...areas.filter(choice => !rightHere(choice)).map(offer),
        ...homes,
        ...nearby.filter(choice => !rightHere(choice)).map(offer)
      ];
    }

    async function openArChoice(choice) {
      if (choice.kind === "site") {
        const site = choice.site;
        return openArBubbles(siteArScene(site, ctx.siteDetail ? await ctx.siteDetail(site).catch(() => null) : await arSiteDetail(site.slug)));
      }
      return openRegionAr(choice.land);
    }

    // The places for the selfie's "_____ nutap" tag, the one to show first: the place
    // AR opened on, then where you stand as AR's place question lists it (a site
    // within 100 m, an area you are inside, the ancestral land you are on, then sites
    // within a mile). Off the map, or without a location, there are none and the tag
    // doesn't show.
    function arNutapPlaces(scene) {
      const here = arUserLocation();
      const names = scene.nutap_first ? [scene.nutap_first] : [];
      if (here && !scene.far) {
        arPlaceChoices(here).forEach(choice => {
          if (choice.kind === "site" || choice.land) names.push(choice.title);
        });
      }
      return [...new Set(names.filter(Boolean))].slice(0, 6);
    }

    // At Ma's House, say, AR asks whether to show Ma's House or Shinnecock
    // Ancestral Land; with only one place to show, it opens straight away.
    // The question teaches a word first: "_____ nutap" (said nuh-dap) is your
    // current location, so each place is offered as "Ma's House nutap",
    // "Shinnecock Ancestral Land nutap". ("Around you", offered off any
    // ancestral land, is not a place name and keeps its plain title.)
    function askArPlace(choices) {
      openSheet(sheetEl);
      if (!listEl) return openArChoice(choices.find(choice => choice.kind === "land"));
      const escape = value => String(value).replace(/[&<>"']/g, character => `&#${character.charCodeAt(0)};`);
      const named = choice => choice.kind === "site" || Boolean(choice.land);
      listEl.innerHTML = `<div class="ar-nutap" role="note" aria-label="nutap, said nuh-dap: your current location">
          <div class="ar-nutap-term" aria-hidden="true"><span class="ar-nutap-blank"></span><span class="ar-nutap-word">nutap</span>
            <span class="ar-nutap-say">(nuh-dap)</span></div>
          <div class="ar-nutap-means" aria-hidden="true">your current location</div>
        </div>
        <div class="ar-choices">${choices.map((choice, index) => `<button class="ar-choice" type="button" data-ar-choice="${index}">
          <strong>${escape(choice.title)}${named(choice) ? ` <span class="ar-nutap-word">nutap</span>` : ""}</strong><span>${escape(choice.note)}</span></button>`).join("")}</div>`;
      listEl.querySelectorAll("[data-ar-choice]").forEach(button => button.addEventListener("click", () => {
        sheetEl?.querySelector("[data-close-sheet]")?.click();
        openArChoice(choices[Number(button.dataset.arChoice)]);
      }, { once: true }));
    }

    // The AR button opens the camera with stories around you, first asking which
    // place when you are near more than one. An app too old for AR bubbles (or a
    // phone without AR) gets a short explanation instead. `straight`: without the
    // question, to set down the little wigwam that was found on the map.
    async function openAr({ straight } = {}) {
      if (arSupported()) {
        if (!arUserLocation()) await requestUserLocation({ silent: true }).catch(() => null);
        const here = arUserLocation();
        const choices = here ? arPlaceChoices(here) : [];
        return choices.length > 1 && straight !== true ? askArPlace(choices) : openRegionAr();
      }
      openSheet(sheetEl);
      const tooOld = window.AndroidApp && !window.AndroidApp.openArNearby;
      if (listEl) listEl.innerHTML = `<p class="summary">${tooOld
        ? "AR needs the newest On This Site app. Update the app, then tap AR again to see stories, people and words from this place floating around you."
        : "This phone doesn't support AR. The stories, people and words are on the map and in Learn."}</p>`;
    }

    // The site AR button: re-checked when a site panel opens or changes, and
    // every few seconds while one is open, as the visitor walks.
    function watch() {
      const detail = document.getElementById("detail");
      if (!detail) return;
      new MutationObserver(syncSiteArButton).observe(detail, { attributes: true, attributeFilter: ["class"] });
      const title = document.getElementById("detail-title");
      if (title) new MutationObserver(syncSiteArButton).observe(title, { childList: true, subtree: true });
      window.setInterval(() => {
        if (detail.classList.contains("open")) syncSiteArButton();
      }, 8000);
    }

    // From AR's "Visitor experiences" bubble (the Android app calls this as AR
    // closes): the place's Community Notes, ready to write in, with the AR photo
    // just taken (a JPEG data URL) attached when there is one.
    async function joinFromAr({ slug, photo } = {}) {
      if (!slug || !ctx.openSite) return false;
      await ctx.openSite(slug, { focus: true });
      let section = null;
      for (let tries = 0; tries < 50 && !section; tries++) {
        section = document.querySelector(`.discussion-section[data-discussion-slug="${CSS.escape(slug)}"]`);
        if (!section) await new Promise(resolve => setTimeout(resolve, 150));
      }
      if (!section) {
        ctx.showBanner?.("Scroll down to Community Notes to add yours.");
        return false;
      }
      // The page open in full, scrolled to the notes. The page renders again as its
      // full details arrive (replacing the notes), so they are found afresh and kept
      // in view until two checks in a row find them in place. Scrolls are instant:
      // a smooth one doesn't take in the app's WebView.
      ctx.setDetailDrawerState?.("expanded");
      const selector = `.discussion-section[data-discussion-slug="${CSS.escape(slug)}"]`;
      for (let tries = 0, steady = 0; tries < 16 && steady < 2; tries++) {
        section = document.querySelector(selector) || section;
        const scroller = section.closest("#detail-body") || document.scrollingElement;
        const offset = section.getBoundingClientRect().top - scroller.getBoundingClientRect().top - 12;
        steady = Math.abs(offset) < 4 ? steady + 1 : 0;
        if (!steady) scroller.scrollTo({ top: scroller.scrollTop + offset });
        await new Promise(resolve => setTimeout(resolve, 250));
      }
      const input = section.querySelector("[data-discussion-input]");
      if (!input) {
        ctx.showBanner?.(photo ? "Log in to post. Your AR photo is in your Photos, in the On This Site album." : "Log in to add your note.");
        return true;
      }
      if (photo && ctx.prepareCommentPhotoFile) {
        const bytes = Uint8Array.from(atob(String(photo).split(",")[1] || ""), char => char.charCodeAt(0));
        await ctx.prepareCommentPhotoFile(section, new File([bytes], "ar-photo.jpg", { type: "image/jpeg" })).catch(() => null);
      }
      input.focus({ preventScroll: true });
      return true;
    }
    if (ctx.openSite) window.NLI_AR_JOIN = joinFromAr;

    return { available: arAppAvailable, openAr, watch, regionArScene, siteArScene, withPlacedPhotos };
  }

  window.NLI_SCAN_SPACES = { create };
}());
