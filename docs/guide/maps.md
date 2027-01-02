# Minimap and map of the world

The maps show only the places that you explored. The server records the chunks near you as you move.

The warm oceans, where the coral reefs grow, have a lighter blue than the other oceans. The survey maps show them too.

Look through a spyglass to discover the land farther in the direction of your view. The map gets a cone of chunks in front of you, up to 2 times the normal distance. The server sets the length and the angle of the cone (see the [settings of the server](settings.md#settings-of-the-server)).

The spyglass discovers only the land that the server can read with no new chunk:

- The chunks that the server has in memory: the chunks in the view distance of each player, and the forced chunks.
- The chunks that a map of Cartofold already has: for example the places that another player explored.

In new land, far from the other players, the cone thus stops near the view distance of the server. The spyglass has no effect in a cave.

Your game keeps a copy of the map of each world in the folder `cartofold/cache` of the game. When you join the world again, the map comes from this copy at once. The server then sends only the places that changed.

## Minimap

The minimap shows the map around you, the north, your arrow and your coordinates.

- Press **Y** to show or hide it.
- Press **[** to zoom out and **]** to zoom in. The minimap has five zoom levels.
- The minimap zooms out when you go faster, also in a vehicle. It has five levels of speed: stopped, walk, sprint, a little faster (a horse, a boat on water) and very fast (an elytra, a boat on ice). The zoom level is the zoom when you stop. The setting `speedZoom` stops this.

The [settings](settings.md) select the shape, the corner of the screen and the size. The minimap can also turn with you.

## Entities

The minimap and the map of the world show the loaded entities near you. Each kind has a color: the players in white, the hostile mobs in red, the animals and the passive mobs in green, the villagers in blue, and the items and the vehicles in yellow. The [settings](settings.md#entities) select the kinds. A server can stop each kind (see the [settings of the server](settings.md#settings-of-the-server)).

A mob or a player shows its head, with no frame. The head comes from the model and the texture of the entity, so the mobs of the other mods also show their heads. A thin black outline of 1 pixel follows the shape of the head, with its ears, its horns and its hat. The setting `headKindOutline` gives the outline the color of the kind. The skull of each head (the largest box of the head) is 12 pixels of the window on the minimap and 16 pixels on the map of the world by default, at each GUI scale. The settings `headSize` change this size on the minimap and on the map of the world. To find the head, the mod looks in the model for a part or a field with the name `head`, then for a part with a name that contains `head`, then for a part with the name `body` (for the mobs that are only a head, for example the ghast and the squid). The ears and the nose next to the head go with it, for example on the rabbit. A mob with none of these parts shows a small front view of its whole model, for example the slime. A fish shows its whole body from the side, and a tropical fish has its own colors. A mob with no model (for example the ender dragon) shows as a dot with the color of its kind. An item on the ground shows the icon of its item, with no frame. The icon has the size and the thin outline of a head. The other entities show as dots. Each view draws at most 64 icons (heads and items): the icons of the nearest entities. The farther entities show as dots. The settings `heads` and `itemIcons` show dots in place of the icons. Your arrow, the north and the waypoints are in front of the heads and of the item icons.

## Map of the world

Press **M** to open the map of the world.

| Action | Control |
| --- | --- |
| Move the map | Drag with the mouse, or use the arrow keys |
| Zoom (up to 64 blocks for one unit of the screen) | Mouse wheel |
| Center the map on you | Space |
| Add a waypoint, or change a waypoint | Right click |
| Click a marker of a layer | Left click |
| Select the surface or the caves | Button at the top left, Page Up, Page Down, Home |
| Show or hide the layers | Button **Layers** |
| Share your map with a player | Button **Share** |
| Open the settings | Button **Settings** |
| Close the map | Escape, or **M** |

The map follows you until you move it. It shows the coordinates under the mouse at the bottom left. A short help for the keys shows at the bottom right. On a narrow window, the help goes on more lines, above the coordinates.

### Share your map

The button **Share** shows the other players on the server. Click a player to offer your map to this player. The player gets a message with two buttons: **Accept** and **Refuse**.

- When the player accepts, the places that you explored go to the map of this player: the surface and the caves, in all the dimensions. The map of the player keeps its own places. Your map does not change.
- The copy is a copy of this time: the places that you explore later do not go to the other player.
- An offer expires after 5 minutes, or when one of the two players leaves. You can send 5 offers each minute.
- The commands `/cartofold share <player>`, `/cartofold share accept <player>` and `/cartofold share refuse <player>` do the same.

### Names of the markers

The map does not draw a name above another name. Zoom in to see the hidden names. A marker under the mouse always shows its name.

## Caves

You are in a cave when you are 5 blocks or more under the surface, in the dark. A cave view then shows the caves at your height, in a band of 16 blocks.

- The minimap shows your band. Its coordinates say "(caves)".
- The map of the world opens on your band.
- On the map of the world, **Page Up** and **Page Down** select the band above or below. **Home** selects the surface.

The setting **Caves** turns this view off. The dimensions with a ceiling, such as the Nether, have no cave view: their map shows the floor under the ceiling.

## Layers

Other mods add layers to the maps, for example territories, routes and markers. Use the button **Layers** of the map of the world to show or hide each layer. The button **HUD** of a layer shows or hides its markers in the [world](waypoints.md#markers-in-the-world).
