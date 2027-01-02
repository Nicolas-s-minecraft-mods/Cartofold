# Cartofold design

Cartofold is a map mod for Minecraft 26.1.2 (NeoForge). It gives one map engine to all the maps of the game: the minimap, the map of the world (key M), the paper maps and the map frames of the other mods. The other mods add layers to all these maps with an API.

## Principles

- One engine: all the views use the same data, the same tiles and the same projection.
- The server owns the data: the server records the exploration and sends it to the clients. Cartofold is necessary on the server and on the client.
- No dependency: Cartofold does not need another mod. The other mods depend on Cartofold, as a required or an optional dependency.
- No change of the vanilla textures: the views draw their own textures. Thus the mods that change the vanilla maps (for example the atlas of the maps of ImmediatelyFast) do not stop Cartofold.
- No generation of chunks: the exploration reads only the chunks that the server has.

## Map engine

### Exploration data

- The server records the map colors of the chunks near each player, as the vanilla maps do: the map color of the top block of each column, the depth of the water and the height for the shading. On the surface, the water of the biomes where coral grows (the biome tag `minecraft:produces_corals_from_bonemeal`: the warm ocean) gets the light blue map color, with the shades of water. The tiles show it in a clear blue (`TileImage.CORAL_WATER_RGB`).
- The data is for each player. A later feature can share the exploration in a team.
- The storage: regions of 512 x 512 blocks, one folder for each dimension, in the folder of the world (`data/cartofold/`). A region file has the colors and the heights of its explored columns, and a mask of the explored columns.
- Every second, the loaded chunks near each player (the view distance of the server, 12 chunks at most) go to its mask. A chunk with no sample, or with a sample older than 2 minutes, goes to a queue. The server thread reads 8 chunks of the queue at most each tick. At each save of the world, the server thread copies the changed regions and masks. The IO threads of the game compress and write the copies. A sample with the same columns does not change the region, so the region needs no save.
- A player that looks through a spyglass also discovers a cone of chunks in the direction of the view, every 5 ticks. The length of the cone is the normal radius times `exploration.spyglassRange` (default 2). Its full angle is `exploration.spyglassAngle` (default 30 degrees). Past the normal radius, a chunk counts when the server has it in memory, or when an existing region has a sample of it. The cone never loads or generates a chunk. The caves do not use the cone.
- A region or a mask with no use for 5 minutes goes out of memory, after its save.
- The server sends to each client the chunks that the player explored in the regions near the player, and in the regions that a view asks for (the map of the world). After the first send, it sends only the changed chunks. The map data of the chunks that the player did not explore stays on the server.
- The client keeps 160 regions at most (about 1 MiB each) in memory. The regions of the last request stay; the other regions go out, the oldest change first.
- The client also keeps the regions on its disk, in `cartofold/cache/<world>` (the server sends the identifier of the world when the player joins). A region that is not in memory comes first from this cache. The request then gives, for each region, the time of the last sample and the number of chunks that the client has. The server sends only the chunks with a later sample. If the server has more old chunks than the client (for example after a shared map), it sends all the chunks of the region.
- In a dimension with a ceiling (the Nether), the map shows the floor under the ceiling: the sampler goes down from the top of the logical height through the ceiling to the air, then to the first block with a color.
- **Caves**: the server also records slices of the caves, in bands of 16 blocks of height (`MapSlice`). A player in a cave (5 blocks or more under the top of its column, with a sky light of 3 or less at its eyes) explores the band of its height, within 6 chunks. In a band, the sampler starts at the top of the band, goes down through the rock to the air, then to the first block with a color (16 blocks under the band at most). The files of a band are in `<dimension>/caves/<band>/`.
- A request of a client gives the regions of each slice that it shows: the surface, and the bands of caves of its views. The server sends the chunks of each slice that the player explored.

### Tiles

- The client makes the textures from the regions: one texture for each region, and textures with less detail for the small scales.
- A change of a region updates only its textures. A cache keeps the textures near the views and frees the others: the textures with no use for 30 seconds, the textures of the regions that the client no longer has, and the oldest textures over 64 MiB.
- The tile files (`TileStore`) keep the images of the map on the disk of the client, for each world, dimension and slice. A tile is a PNG image of 512 x 512 pixels. The level `k` of the tile pyramid has `2^k` blocks for each pixel, from 1 to 64. A tile of the level 0 covers one region. A tile of a higher level covers the 4 tiles of the level below it.
- Each PNG file has a chunk `cfMd`. It holds the version of the format, the time of the last sample and the number of chunks of the tile. The file `format.txt` of the world holds the version too. A different version removes the tiles of the world. Newer data for a region removes its tile of the level 0.
- A view with 8 blocks or more for each pixel draws the tiles of the pyramid from the disk. It thus draws few textures: about 20 of 1 MiB on a screen of 1920 x 1080. Above them, it draws the regions that the client has now. The tiles of the disk can be up to 30 seconds older.
- After each write of a tile of the level 0, an IO thread makes its parent tiles again, up to the level 6. A parent pixel takes the first opaque pixel among its 4 child pixels. Thus a small explored area stays visible at a far zoom.
- The folder of the tiles of a world can be new. Then an IO thread makes the tiles of all the regions in the cache of the regions.
- The client settings `maps.tileCache` (default on) and `maps.tileCacheSize` (default 512 MiB) turn the tile files on or off and give their size limit for all the worlds. Over the limit, the tiles with the oldest use go out. A read of a tile sets the time of its file.
- When the client has no data for a region, a view draws the tile file of the region. Thus on entry the map shows at once, also the regions out of the request to the server. The data of the region replaces the tile when it comes.
- The cache of the regions writes or reads a region. It then also updates the tile of the level 0 of this region, if the tile is missing or older. The reads and the writes run on the IO threads.
- A view of an operator can ask for all the chunks of a dimension. After this request, the regions of this dimension that get chunks do not go to the disk until the player leaves the world. Thus the disk keeps only the chunks that the player explored.

### Map view

- A view draws the tiles in a rectangle of the screen, with a center, a scale and a rotation. The projection gives the pixel of a block and the block of a pixel.
- The view then draws the layers, in their order, and the markers.
- The client keeps the shape of each area: its chunks as rows, and its border as long lines. The shape changes only with the layers, or with the exploration for an area with only the explored chunks. A marker out of the view has no draw. The markers of a layer have one draw for the shapes, and one draw for each texture of icon.
- The minimap, the map of the world, the paper maps and the map frames use the same view.

## Views

- **Minimap**: on the screen, square or round, with 7 zoom levels (16 blocks to 1/4 block in one unit of the screen), the north, the player arrow and the coordinates. The minimap zooms out when the player goes faster. The settings give the speeds, the strongest zoom out and the farthest zoom level. The north is at the top, or the map turns with the player. The key Y shows and hides it, and the keys [ and ] change the zoom. The player selects the corner of the screen and the size. The settings are in `config/cartofold-client.toml`.
- **Map of the world** (key M): move with the mouse and the arrow keys, zoom with the wheel (1 unit of the screen for 64 blocks to 8 units for one block), the space key centers the map on the player, the coordinates under the mouse. The map follows the player until the player moves it. The client asks the server for the regions near the center of the map (121 regions at most) and the regions near the player. The tile files show the other regions. Below 1 unit of the screen for 8 blocks, the map shows no entity markers (mobs, items). The names and the borders of the layers stay.
- **Caves**: in a cave, the minimap shows the band of the player, and its coordinates say "(caves)". The map of the world opens on the band of the player; its button at the top left and the keys Page Up, Page Down and Home select the surface or a band. A map frame shows a band with `slice`. The setting `minimap.caves` turns the cave view off.
- **Waypoints of the player**: a name, a color, an icon, a position. An icon is a drawing of 12 x 12 pixels on a gray square with the edges of a button, and the color of the waypoint tints only the drawing. A waypoint with no icon shows as a diamond. The server keeps them (`data/cartofold/waypoints/<uuid>.json`, 256 at most) and sends them to the client. The key B adds a waypoint at the player, and a right click on the map of the world adds or changes a waypoint. The minimap and the map of the world show them: a waypoint out of the minimap stays on its side. A death adds a waypoint, and the 3 last deaths stay.
- **Markers in the world** (HUD): the screen of the game shows the waypoints, the banners and the markers of the layers with the kind `HUD` at their positions in the world, with an icon, a name and a distance. The key U shows and hides them. The settings hide the near and the far markers (50 and 1000 blocks by default), and change the opacity, the height above the position, the size, the names and the distances. The player can hide each layer in the world. The draw of the world gives the matrices of the camera, and a layer of the screen projects each marker with them. A near marker is above a far marker.
- **Settings of the client**: the minimap, the map of the world, the resolution of the land (full, half or quarter) and the visibility of the layers, in `config/cartofold-client.toml`. The settings screen opens from the list of the mods and from the button of the map of the world.

## Layer API

- A layer draws on all the views: fills and borders of chunks (for example territories), lines (for example routes), markers with an icon, a name, a tooltip and a click.
- Each layer has an order and a visibility for each kind of view (minimap, map of the world, paper maps, frames, markers in the world). The player can hide a layer with the "Layers" button of the map of the world. A layer can show its parts only on the explored chunks.
- A mod of the server gives the content of its layer to the clients with `CartofoldLayers`: for all the players (the players that join later also get it), or for one player. A new content replaces the old content. The client keeps the layers until it leaves the world.
- A click on a clickable marker posts a `MarkerClickEvent` on the server, only for a marker that the server sent to this player.
- A mod of the client can also draw a layer itself, with `CartofoldClientLayers` and a `MapLayerRenderer`.
- A **map frame** (`MapFrame`) is a widget for the screens of the other mods: a map view with a selection of layers, a center and a scale, the player and the waypoints. It can follow the player, and the mouse can move it, zoom it and click its markers. For example the journal and the admin screen of Folkhold. Each open view (the map of the world, each frame) asks the server for its regions.
- The API is in the packages `api` and `api.client`, with Javadoc and the guide [api.md](api.md). Each release puts the jar, the sources jar and the Javadoc jar in GitHub Packages.

## Paper maps

- The paper maps of Cartofold are items of their own: the **empty survey map** and the **survey map**. The vanilla maps stay vanilla: Cartofold does not change them, so it does not compete with the other mods that change the vanilla maps. The mods that interact with the survey maps use the API of Cartofold.
- Recipe of the empty survey map: a compass in the middle, paper on the sides and ink sacs in the corners. A use gives a survey map around the player, with the center on the grid of the vanilla maps.
- A survey map has 128 x 128 pixels, a center, a scale and markers, as a vanilla map. The storage of the Overworld keeps its data (`cartofold_survey_map_<id>`).
- In the hand of a player, the pixels within 128 blocks get the colors of the exploration data of Cartofold, every 10 ticks. A spyglass in the inventory makes the radius 3 times larger. The update never loads or generates a chunk: a loaded chunk with no data goes to the queue of the samples.
- The client draws the pixels and the layers in one texture, then the markers and the player, with the poses of the vanilla maps in the hand and in the item frames. The layers show only on the explored pixels.
- **Markers of blocks**: a player marks a place on a survey map from a block, as with a banner on a vanilla map: a use of the map on the block adds a marker with an icon and a name, and a second use removes it. The banners (with their colors and their names) and the lodestone (the pin `cartofold:waypoint`) are sources of Cartofold. Another mod adds its own blocks with `PaperMapMarkers` (for example the heart of a village of Folkhold). A marker of a block that changes goes away from the map.
- **Cartography table**: the table works with the survey maps as the vanilla table with the vanilla maps. A paper zooms a map out, a glass pane locks a copy, and an empty survey map gives a copy. With a survey map and a paper, the buttons of the screen select:
  - a move of the map by half of its side to the north, the south, the west or the east (the game puts the center of a map on a fixed grid). The moved map is a new map with the same scale and the explored pixels in their new places;
  - an update of the map at a distance: when the player takes the map, the server paints its pixels from the chunks that are already generated, 1024 chunks at most (the chunks with unexplored pixels first) and 4 chunks each tick. A chunk that is not loaded loads from the disk with a ticket, and the server thread does not wait for it. The paper is the cost.
  - the zoom. The same button again also selects the zoom. A locked map does not zoom, move, update or lock again.
- **Screen of the table**: the client puts its own screen in place of the vanilla screen of the table. With a vanilla map or with no map, this screen is the vanilla screen. With a survey map, it shows the buttons of the moves between the slots, and a panel at the right: the action, a large preview of the result, the cost (the item that the table uses), the zoom and update buttons, and the reason when there is no result. The client and the server use the same rules for the result (`SurveyTableOutcome`). The screen of another mod for the table stays in place: then the survey maps have no buttons.
- The server sends to a player the survey maps of its inventory, of its open menu and of the item frames within 64 blocks.

## Compatibility

- ImmediatelyFast and Moonlight change the rendering of the vanilla maps. Cartofold draws its own textures (the tiles of its views and the survey maps) and does not change the vanilla maps.
- Xaero's Minimap and Xaero's World Map can stay with Cartofold. The modpack of Folkhold uses Cartofold in their place when the minimap and the map of the world of Cartofold are ready.

## Roadmap

| Milestone | Scope |
| --- | --- |
| M0 · Foundations | The Gradle project, the CI, the conventions, this document, the release workflow |
| M1 · Map engine | The exploration data on the server, the tiles, the map view |
| M2 · Minimap and world map | The minimap, the map of the world, the waypoints of the player, the settings |
| M3 · Layer API | The layers of the other mods, the map frames, the publication of the API |
| M4 · Paper maps | The paper maps, their waypoints, the spyglass, the cartography table |
