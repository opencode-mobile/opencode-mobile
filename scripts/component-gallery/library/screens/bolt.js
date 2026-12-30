(() => {
  const { defineScreen, screenParts } = window.DSLibrary;
  const { screen, column, group, row, text, wide, split, rows, carousel, quick, drawing } = screenParts;

  /** A small vehicle, seen from the side, on nothing. `tall` is a van. */
  const vehicle = (paint, tall = false) => drawing(64, 40, `<ellipse cx="32" cy="33" rx="27" ry="3" fill="#7f8a86" opacity=".35"/><path d="${tall ? "M6 30V14q0-6 6-6h28q5 0 8 4l6 8q5 1 5 6v4z" : "M4 30v-6q0-5 6-6l7-1 7-6q2-2 6-2h9q4 0 7 3l6 6q8 1 8 7v5z"}" fill="${paint}"/><path d="${tall ? "M12 12h12v7H12zM27 12h12q3 0 5 3l3 4H27z" : "M22 17l5-4q1-1 4-1h1v5zM35 12h4q3 0 5 2l4 3H35z"}" fill="#26302c"/><circle cx="17" cy="31" r="5" fill="#26302c"/><circle cx="47" cy="31" r="5" fill="#26302c"/><circle cx="17" cy="31" r="2" fill="#c9d1ce"/><circle cx="47" cy="31" r="2" fill="#c9d1ce"/>`);
  const ROWBOAT = drawing(64, 40, '<path d="M4 20h56q-3 13-13 13H17Q7 33 4 20z" fill="#b9763a"/><path d="M12 24h40" stroke="#8b5426" stroke-width="2"/><path d="M20 8l26 22M46 8L20 30" stroke="#5e6462" stroke-width="2.5" stroke-linecap="round"/>');
  const SLEDGE = drawing(64, 40, '<path d="M8 16h40M16 16v12M40 16v12" stroke="#8b5426" stroke-width="4" stroke-linecap="round"/><path d="M6 30h44q8 0 8-10" fill="none" stroke="#5966f3" stroke-width="3.5" stroke-linecap="round"/>');
  /** Streets, water and a route, drawn in the colours of the style. The library has no map. */
  const streets = (ctx, name) => `<div class="screen-map" role="img" aria-label="${name}"><svg viewBox="0 0 400 480" preserveAspectRatio="xMidYMin slice" aria-hidden="true"><path class="water" d="M-10 330q90-70 180-30t240-60v260H-10z"/><path class="park" d="M205 100l62 4-4 36-60 2z"/><path class="street" d="M-10 78l420 24M112-10l16 330M200-10l-10 330M276-10l-20 330M-10 150l420-14M-10 30l420-24M-10 214l420 10"/><path class="route" d="M119 146l-3-61 154 9"/><circle class="start" cx="119" cy="146" r="5"/><rect class="end" x="265" y="89" width="10" height="10" rx="2"/></svg></div>`;
  /** A panel at rest over a page that stays live. Bottom Sheet always covers the page with a scrim.
      It and the card at the top scroll as one over the map, so neither can cover the other when the words are large or the window low. */
  const restingSheet = (ctx, content) => `<div class="screen-resting">${ctx.render("surface", { level: "raised", corner: "lg", content: `<i class="screen-grabber"></i>${content}` })}</div>`;
  const placeRow = (glyph, title, subtitle) => ({ look: "disc", lines: "two", leading: "icon", leadingContent: glyph, title, subtitle });
  const BALLOON = drawing(64, 40, '<path d="M20 14a12 12 0 0 1 24 0q0 7-8 14h-8q-8-7-8-14z" fill="#2b8659"/><path d="M28 28q-5-7-4-20 3-5 8-6 5 1 8 6 1 13-4 20z" fill="#dfe4e2"/><path d="M29 28l1 4M35 28l-1 4" stroke="#26302c" stroke-width="1"/><rect x="28" y="32" width="8" height="6" rx="1.5" fill="#8b5426"/>');
  /** The bar at the bottom of the main pages. */
  const places = (ctx, selected) => ctx.render("tabBar", { selected, items: [["home", "Start"], ["receipt", "Trips"], ["user", "Me"]].map(([glyph, label]) => ({ glyph, label })) });
  /** Rows with a line between them, which the rows on the home page do not have. */
  const lined = (ctx, items) => ctx.render("listGroup", { look: "ruled", header: "", footer: "", rows: items });
  /** The same drawing with room round it, as the small pictures of past trips have. */
  const roomy = (source) => drawing(112, 112, `<svg x="24" y="36" width="64" height="40" viewBox="0 0 64 40">${decodeURIComponent(source.slice(source.indexOf(",") + 1)).replace(/^<svg[^>]*>|<\/svg>$/g, "")}</svg>`);
  /** The same drawing without the empty edge round it, as large as a tile takes. */
  const near = (source, box) => source.replace(encodeURIComponent('viewBox="0 0 64 40"'), encodeURIComponent(`viewBox="${box}"`));
  const picture = (ctx, source) => ctx.render("image", { source, ratio: "square", fit: "contain", accessibilityLabel: "" });
  defineScreen({
    id: "refBoltHome",
    title: "Travel home",
    summary: "Made for Bolt, light. News, four ways to travel, a place to type a pier, and the last places.",
    render: (ctx) => screen(ctx, {
      bottomBar: places(ctx, 0),
      content: column(ctx, [
        carousel(ctx, 347, "News", [["bell", "The north quay is open again", "Boats leave from both sides"], ["gift", "A lantern for every tenth trip", "Fetch it at any pier"]].map(([glyph, title, body]) => ctx.render("inlineNotice", { tone: "info", glyph, title, body, action: "dismiss" }))),
        text(ctx, "title", "Out before the rain?"),
        ctx.render("grid", { columns: "two", items: [["Cars", "With a driver", near(vehicle("#dfe4e2"), "2 6 60 33")], ["Boats", "Row it yourself", near(ROWBOAT, "2 4 60 33")], ["Sledges", "In the snow", near(SLEDGE, "3 7 58 31")], ["Balloons", "On calm mornings", near(BALLOON, "14 0 36 40"), { label: "New", tone: "accent", accessibilityLabel: "New" }]].map(([title, caption, source, badge]) => `<div class="screen-bolt-way">${ctx.render("surface", { level: "sunken", corner: "sm", content: ctx.render("mediaTile", { shape: "wide", align: "center", title, caption, source, badge, badgePlace: "topStart" }) })}</div>`) }),
        ctx.render("surface", { level: "sunken", corner: "sm", look: "bolt.field", content: split(ctx, [ctx.render("button", { look: "bolt.search", size: "medium", emphasis: "tertiary", leadingIcon: "search", label: "Which pier?" })], [ctx.render("button", { look: "bolt.later", size: "compact", emphasis: "secondary", leadingIcon: "calendarClock", label: "At dusk" })]) }),
        rows(ctx, [placeRow("bookmark", "Lantern Museum", "4 Cooper Lane"), placeRow("music", "Harbour bandstand", "Pier 9, east side"), placeRow("gift", "Aunt Vera", "Mill Hill 27")]),
      ]),
    }),
  });

  defineScreen({
    id: "refBoltActivity",
    title: "Trips so far",
    summary: "Made for Bolt, light. The last trip in a card with its map, and the earlier ones in rows with a picture and a price.",
    render: (ctx) => {
      const trip = (source, title, subtitle, price) => ({ look: "bolt.past", lines: "two", leadingSize: "large", title, subtitle, leadingSlot: picture(ctx, roomy(source)), trailingSlot: text(ctx, "body", price, "muted") });
      return screen(ctx, {
        look: "roomy",
        topBar: ctx.render("topBar", { size: "large", title: "Trips", actions: [{ glyph: "sliders", label: "Choose what to show" }] }),
        bottomBar: places(ctx, 1),
        content: column(ctx, [
          ctx.render("card", {
            look: "tight", emphasis: "plain", media: "top", title: "", body: "",
            mediaContent: `<div class="screen-bolt-mapBox">${streets(ctx, "Map of the trip from Mill Hill to the museum")}</div>`,
            content: `<div class="screen-bolt-last">${picture(ctx, roomy(ROWBOAT))}${split(ctx, [group(ctx, [group(ctx, [text(ctx, "body", "Rowing boat, 40 min"), text(ctx, "caption", "This morning, 9:15", "muted")], "xxs"), `<div>${ctx.render("button", { look: "bolt.small", size: "compact", emphasis: "secondary", label: "Row again" })}</div>`], "md")], [text(ctx, "body", "€ 6.50", "muted")], { align: "top" })}</div>`,
          }),
          lined(ctx, [trip(ROWBOAT, "Rowing boat, 25 min", "Sunday, 16:40", "€ 4.20"), trip(SLEDGE, "Sledge, two hills", "Saturday, 11:05", "€ 3.00"), trip(vehicle("#6b7773"), "Heron, 18 min", "3 November, 20:30", "€ 9.10"), trip(vehicle("#dfe4e2", true), "Goose, 31 min", "28 October, 8:00", "€ 14.75")]),
        ]),
      });
    },
  });

  defineScreen({
    id: "refBoltAccount",
    title: "Me",
    summary: "Made for Bolt, light. A name with a rating, rows with a line between them, and a second block of rows after a band.",
    render: (ctx) => {
      const more = (glyph, title) => ({ look: "plain", title, leading: "icon", leadingContent: glyph, trailing: "chevron" });
      const offer = (glyph, title, subtitle, count) => ({ ...more(glyph, title), look: "bolt.place", lines: "two", subtitle, ...(count ? { trailing: "none", trailingSlot: ctx.render("badge", { kind: "count", tone: "accent", count }) + ctx.render("icon", { glyph: "chevronRight", tone: "faint", size: "large" }) } : {}) });
      return screen(ctx, {
        look: "roomy",
        topBar: ctx.render("topBar", { size: "large", title: "Me", actions: [] }),
        bottomBar: places(ctx, 2),
        content: column(ctx, [
          split(ctx, [group(ctx, [text(ctx, "heading", "Odile Marsh"), row(ctx, [ctx.render("icon", { glyph: "star", size: "small", fill: "solid", tone: "accent" }), text(ctx, "label", "4.8 of 5"), ctx.render("icon", { glyph: "info", size: "small", tone: "muted" })], "xs")], "xs")], [ctx.render("avatar", { size: "large", content: "icon", glyph: "camera", accessibilityLabel: "Show your face" })]),
          lined(ctx, [more("user", "Crew and guests"), more("card", "The blue card"), more("note", "Logbook"), more("shield", "Life jackets"), more("pin", "Moorings"), more("settings", "Oars and lamps")]),
          wide(ctx, '<div class="screen-bolt-band"></div>'),
          lined(ctx, [offer("heart", "Friends of the harbour", "Quieter boats, softer seats"), offer("bag", "Found on board", "One glove and an umbrella", 2), offer("ticket", "Lantern night", "First Friday, bring a jar")]),
        ]),
      });
    },
  });

  defineScreen({
    id: "refBoltRoute",
    title: "Crossing",
    summary: "Made for Bolt, light. Two fields for the ends of a trip, the second one in use, and places with how far they are.",
    render: (ctx) => {
      const beside = (glyph, name) => ctx.render("iconButton", { emphasis: "tertiary", glyph, accessibilityLabel: name });
      const place = (glyph, title, subtitle, far) => ({ look: "bolt.place", lines: "two", title, subtitle, leading: "icon", leadingContent: glyph, trailing: "value", trailingContent: far });
      return screen(ctx, {
        look: "roomy",
        topBar: ctx.render("topBar", { leading: "close", leadingAction: { look: "bolt.bare" }, title: "Crossing", actions: [] }),
        content: group(ctx, [
          `<div class="screen-bolt-ends">${ctx.render("fieldGroup", { rail: "marks", accessibilityLabel: "The trip", fields: [
            { state: "filled", value: "Mill Hill 27", accessibilityLabel: "First pier" },
            { state: "focused", value: "", placeholder: "Then?", accessibilityLabel: "Last pier", trailing: ctx.render("iconButton", { size: "compact", emphasis: "secondary", glyph: "map", accessibilityLabel: "Point at it on the map" }) },
          ] })}<div class="screen-bolt-beside">${beside("plus", "Add a stop")}${beside("swap", "Turn the trip around")}</div></div>`,
          lined(ctx, [place("bookmark", "Lantern Museum", "4 Cooper Lane", "1.2 km"), place("music", "Harbour bandstand", "Pier 9, east side", "3.5 km"), place("gift", "Aunt Vera", "Mill Hill 31", "80 m"), place("pin", "Upper lock", "By the towpath", "5.1 km"), place("plane", "Balloon field", "Behind the orchard", "11 km"), place("music", "Choir hall", "Tanner Street 6", "2.7 km"), place("pin", "Night ferry", "Gate C, after ten", "8.4 km")]),
        ], "sm"),
      });
    },
  });

  const CARS = [["Wren", "3 min · 4 seats · Small and quick to park", "€ 7.40", vehicle("#dfe4e2")], ["Heron", "5 min · 4 seats · Long doors, room for a cello", "€ 9.10", vehicle("#6b7773")], ["Goose", "8 min · 6 seats · Brings the whole choir", "€ 12.85", vehicle("#dfe4e2", true)], ["Kingfisher", "11 min · 4 seats · Polished every morning", "€ 18.20", vehicle("#c39a3f")]];
  defineScreen({
    id: "refBoltChoose",
    title: "Choose a car",
    summary: "Made for Bolt, light. A sheet over a map with four cars, each with its price, and under them, always in view, how to pay and one large button.",
    render: (ctx) => screen(ctx, { placement: "fill", content: streets(ctx, "Map of the way from Mill Hill to the museum") }, ctx.render("bottomSheet", {
      state: "open", framed: false, title: "Four cars close by",
      content: group(ctx, [
        ...CARS.flatMap(([title, subtitle, price, source], i) => [...(i > 1 ? [ctx.render("divider", { inset: "start" })] : []), ctx.render("listItem", { look: "bolt.trip", lines: "three", leadingSize: "wide", state: i ? "enabled" : "selected", title, subtitle, leadingSlot: picture(ctx, source), trailingSlot: text(ctx, "heading", price) })]),
      ], "sm"),
      foot: ctx.render("listItem", { lines: "two", leading: "icon", leadingContent: "card", title: "Blue card", subtitle: "For the choir", trailing: "control", pressable: true, trailingContent: ctx.render("iconButton", { emphasis: "primary", size: "match", glyph: "calendarClock", accessibilityLabel: "Choose a time" }) }),
      actions: [{ label: "Ask for a Wren" }],
    })),
  });

  defineScreen({
    id: "refBoltRide",
    title: "Car on its way",
    summary: "Made for Bolt, light. A map, and a panel over it with the car, the driver, what you can do and the stops.",
    render: (ctx) => screen(ctx, { placement: "fill", floatingTop: ctx.render("surface", { level: "raised", content: split(ctx, [ctx.render("statusLabel", { tone: "success", label: "Mill Hill 27" }), ctx.render("icon", { glyph: "arrowRight", size: "small", tone: "muted" }), text(ctx, "caption", "Lantern Museum")], [quick(ctx, "plus", "Add a stop")], { glyphEdge: "end" }) }), content: `${streets(ctx, "Map with the car two streets away")}<div class="screen-bolt-ride" role="region" tabindex="0" aria-label="The trip, over the map">${restingSheet(ctx, column(ctx, [
      split(ctx, [group(ctx, [text(ctx, "display", "Here in 4 min"), text(ctx, "caption", "Wait by the green gate", "muted")], "xs")], [`<div class="screen-car">${ctx.render("image", { source: vehicle("#dfe4e2"), ratio: "wide", fit: "contain", accessibilityLabel: "A pale grey car" })}</div>`]),
      ctx.render("listItem", { lines: "two", title: "Odile", titleIcon: "star", titleIconLabel: "Well liked", subtitle: "Grey Wren, 4.9 of 5", leadingSlot: ctx.render("avatar", { size: "large", content: "image", source: "sample:5", initials: "", accessibilityLabel: "" }), trailingSlot: ctx.render("tag", { label: "FJ 204 K" }) }),
      ctx.render("grid", { columns: "three", items: [["phone", "Call"], ["send", "Write"], ["shield", "Safety"]].map(([glyph, accessibilityLabel]) => ctx.render("iconButton", { label: "below", emphasis: "secondary", glyph, accessibilityLabel })) }),
      wide(ctx, ctx.render("divider")),
      ctx.render("stepList", { steps: [{ title: "Mill Hill 27", body: "By the green gate", state: "current" }, { title: "Lantern Museum", body: "About 14 minutes later", state: "upcoming" }] }),
      wide(ctx, ctx.render("divider")),
      ctx.render("listItem", { lines: "two", leading: "icon", leadingContent: "card", title: "Blue card", subtitle: "For the choir", trailingSlot: text(ctx, "heading", "€ 7.40") }),
      ctx.render("button", { width: "fill", emphasis: "secondary", label: "Cancel the car" }),
    ]))}</div>` }),
  });
})();
