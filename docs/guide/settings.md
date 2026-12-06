# Keys and settings

## Keys

| Key | Action |
| --- | --- |
| M | Open the map of the world |
| Y | Show or hide the minimap |
| `[` and `]` | Zoom out and zoom in the minimap |
| B | Add a waypoint at your position |
| U | Show or hide the markers in the world |

Change the keys in the controls of the game.

## Settings

Open the settings from the list of the mods, or with the button **Settings** of the map of the world. The screen has the buttons **Settings of the client** and **Settings of the server**. The file of the client is `config/cartofold-client.toml`.

When you open a section of the settings with the keyboard, the focus goes to the button **Done**. Thus no tooltip covers the rows. Push Tab to go to the rows.

### Minimap

| Setting | Default | Description |
| --- | --- | --- |
| `enabled` | true | Show the minimap. |
| `shape` | `SQUARE` | `SQUARE` or `ROUND`. |
| `corner` | `TOP_LEFT` | The corner of the screen. |
| `size` | 100 | The size in units of the screen, from 48 to 256. |
| `zoom` | 2 | The zoom level, from -2 (far) to 4 (near). Each level doubles the size of the land: -2 shows 16 blocks in one unit of the screen. |
| `speedZoom` | true | Zoom out the minimap when you go faster. The zoom level is then the zoom when you stop. |
| `speedZoomStart` | 0.5 | The speed of the first zoom out, in blocks each second. A walk is about 4.3, a sprint about 5.6. |
| `speedZoomFull` | 15.0 | The speed of the strongest zoom out, in blocks each second. An elytra is about 30. |
| `speedZoomOut` | 5.0 | The strongest zoom out, from 1 to 16: 5 shows 5 times more land on each side. |
| `speedZoomLimit` | -2 | The zoom with the speed does not go farther than this zoom level. |
| `rotate` | false | Turn the minimap with you. |
| `coordinates` | true | Show your coordinates. |
| `waypoints` | true | Show the waypoints. |
| `caves` | true | Show the caves at your height. |

### Map of the world

| Setting | Default | Description |
| --- | --- | --- |
| `waypoints` | true | Show the waypoints. |
| `waypointNames` | true | Show the names of the waypoints. |

### Markers

| Setting | Default | Description |
| --- | --- | --- |
| `scale` | 1.0 | The scale of the markers, of their names and of the arrow of the player, from 0.5 to 3. |

### Maps

| Setting | Default | Description |
| --- | --- | --- |
| `resolution` | `FULL` | The resolution of the land on the minimap, on the map of the world and in the map frames: `FULL`, `HALF` or `QUARTER`. A lower resolution uses less memory. |
| `tileCache` | `true` | Keep the images of the map on the disk, in `cartofold/tiles`. The map then shows at once when you enter a world, and the far zoom shows the explored areas. A change applies at the next entry in a world. |
| `tileCacheSize` | `512` | The largest size of the images of the map on the disk, for all the worlds, in MiB (16 to 65536). Over this size, the images with the oldest use go out. |

### Layers

| Setting | Default | Description |
| --- | --- | --- |
| `hidden` | empty | The identifiers of the hidden layers. |
| `bannerViews` | `BOTH` | The views of the banners: `MINIMAP`, `WORLD_MAP` or `BOTH`. |

### Markers in the world

| Setting | Default | Description |
| --- | --- | --- |
| `enabled` | true | Show the markers in the world. The key U also changes it. |
| `waypoints` | true | Show the waypoints. |
| `minDistance` | 50 | Hide the markers nearer than this distance, in blocks. |
| `maxDistance` | 1000 | Hide the markers farther than this distance, in blocks. 0 shows all the far markers. |
| `opacity` | 80 | The opacity of the markers, in percent, from 10 to 100. |
| `height` | 10.0 | The height of a marker above its position, in blocks, from 0 to 64. |
| `scale` | 0.5 | The size of the markers, from 0.5 to 4. |
| `names` | true | Show the names. |
| `distances` | true | Show the distances. |
| `hiddenLayers` | empty | The identifiers of the layers that do not show in the world. |

### Entities

The section `entities` selects the loaded entities on the minimap, and its section `worldMap` selects them on the map of the world, with the same names. Each entity shows as a head or as a dot (see [Entities](maps.md#entities)). The client knows only the entities near you, so the entities show only near you.

| Setting | Default | Description |
| --- | --- | --- |
| `players` | true | Show the other players, in white. The map of the world shows their names. A player that sneaks hides its name. |
| `hostile` | true | Show the hostile mobs, in red. |
| `passive` | true | Show the animals and the other passive mobs, in green. |
| `villagers` | true | Show the villagers and the wandering traders, in blue. |
| `objects` | false | Show the items on the ground, the boats and the minecarts, in yellow. |
| `height` | 24 | Show only the entities at most this number of blocks above or below you, from 0 to 512. 0 shows the entities at all heights. The two views use it. |
| `hiddenKinds` | empty | The identifiers of the kinds of entities of the other mods that the maps do not show, for example `mymod:caravans`. The two views use it. |
| `heads` | true | Show the head of each mob and player, in place of a dot. A mob with no head in its model shows a small front view of its model. The two views use it. |
| `itemIcons` | true | Show the icon of each item on the ground, in place of a dot. The setting `objects` selects if the items show. The two views use it. |
| `headSize` | 12 | The size of the skull of a head and of an item icon on the minimap, in pixels of the window, from 4 to 64. The GUI scale does not change it. The section `worldMap` has its own `headSize` for the map of the world, with the default 16. A configuration file keeps its value: delete the line to get the new default. |
| `headKindOutline` | false | Give the outline of a head or of an item icon the color of the kind of the entity (for example red for a hostile mob), in place of black. The two views use it. |

Other mods can give their entities a kind with its own color (for example the caravans of a mod). Such an entity keeps the setting of its kind of Cartofold: a caravan that is a passive mob shows only when `passive` is true.

## Settings of the server

The file of the server is `serverconfig/cartofold-server.toml`, in the folder of the world. A change of the file goes to the players at once.

| Setting | Default | Description |
| --- | --- | --- |
| `entities.players` | true | Let the maps of the players show the other players. |
| `entities.hostile` | true | Let the maps of the players show the hostile mobs. |
| `entities.passive` | true | Let the maps of the players show the animals and the passive mobs. |
| `entities.villagers` | true | Let the maps of the players show the villagers and the wandering traders. |
| `entities.objects` | true | Let the maps of the players show the items and the vehicles. |
| `entities.sameTeamOnly` | false | The maps of a player show only the other players of its team (`/team`). A player with no team sees no other player. |
| `exploration.spyglassRange` | 2.0 | A player that looks through a spyglass discovers a cone in the direction of the view. The length of the cone is the normal radius times this factor, from 1 to 4. Only the chunks that the server has in memory and the chunks with map data count. |
| `exploration.spyglassAngle` | 30.0 | The full angle of the cone of the spyglass, in degrees, from 5 to 90. |

A setting at false hides this kind of entity on the maps of all the players, for a fair game. A changed client can still see the entities near its player.
