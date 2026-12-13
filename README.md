# AISwap

[简体中文](README.zh-CN.md)

AISwap lets you give Minecraft entities another mob's AI, either one at a time or through world-wide randomization.

| Minecraft Java Edition | Loader | Minimum loader version | Fabric API | Java |
| --- | --- | --- | --- | --- |
| 26.1.2 | NeoForge | 26.1.2.130 | — | 25 |
| 26.3 | NeoForge | 26.3.0.118 | — | 25 |
| 26.3 | Fabric | 0.19.3 | 0.166.2+26.3 | 25 |

Install the AISwap JAR that matches your Minecraft version and loader. The Fabric build also requires Fabric API.

## Choose AI for an entity

- Find the **AI Selector** in the Creative inventory under **Tools & Utilities**, or use `/give @s aiswap:ai_selector`. Right-click an entity while holding the selector to open its AI menu.
- Right-click in the air for nearby entities. Use **Search and filter (搜索与分类)** to find a partial registry ID, English name, or Chinese alias for a vanilla source. Leave the field blank to browse a category. Switch between replacement and overlay without losing the filter.
- Open **World rules (世界规则)** from either screen or run `/aiswap settings`. Switches apply immediately; numeric fields have Save and Reset to default buttons. Changes affect every dimension. The menu also includes blacklists, overrides, and bulk overlay rules.
- Look at an entity within 24 blocks and run `/aiswap`, or run `/aiswap nearby` to choose from a list that shows distance, ID, and coordinates. Use the list for entities that are hard to select directly, such as dropped items and display entities.
- Choose an AI source from the paginated list, which is sorted by registry ID. Hover over a button to see the source ID. Reopen the same entity's menu to change or restore its AI. Choosing the host's own type also restores its native AI.
- To apply a source directly, run `/aiswap apply <entity_uuid> minecraft:bat`. To restore the host's native AI, run `/aiswap apply <entity_uuid> restore`.

The single-player world owner and server players with game master permissions can use AISwap. Mobs and other entities can host AI, including projectiles and dropped items. Players and individual parts of multipart entities are excluded. Enable AI on mobs with the `NoAI` tag before assigning a source.

On every supported build, use `aiswap` in the server console or over RCON to view usage, `aiswap rule` to manage settings, or `aiswap apply <entity_uuid> <source_id|restore>` to change AI on a loaded entity in the command's dimension. These commands work with zero players online. The interactive menus open in game, and in-game entity selection still checks distance and line of sight. Manually assigning trident AI requires a live return target in the same dimension.

On NeoForge 26.1.2 and Fabric 26.3, administrators can also run `/aiswap selftest <entity_uuid>` to run up to 60 borrowed-AI driver ticks and report a mob's movement.

## Overlay multiple AI sources

Look at an entity and run `/aiswap overlay`, or choose **Overlay AI (叠加 AI)** in the AI Selector. All added sources run together. The host averages their movement and facing contributions, and each source triggers its own attacks. Movement and facing each have a toggle per source and start enabled. The source list and both toggles are saved with the entity.

- `/aiswap overlay add <entity_uuid> <source_id> [movement] [facing]` adds a source with optional `true` or `false` settings.
- `/aiswap overlay movement <entity_uuid> <source_id> <true|false>` and `/aiswap overlay facing <entity_uuid> <source_id> <true|false>` change one setting at a time.
- `/aiswap overlay list <entity_uuid>` shows active sources. Use `/aiswap overlay remove <entity_uuid> <source_id>` to remove one or `/aiswap overlay clear <entity_uuid>` to restore native AI.
- In the overlay menu, enable **Keep native AI (保留原生 AI)** before adding a source to keep the mob's current target and memories. Native AI, movement, and facing each have a separate setting. For example, `/aiswap overlay native <entity_uuid> true false true` keeps native AI and its facing while leaving movement to the overlays. The native AI option defaults to off.

Adding the first overlay ends the current single-source replacement. Applying a replacement ends the overlay. Full model pose and held-item projection are available in single-source replacement.

### Overlay rules by entity type

Use `/aiswap rule overlay add <match> <source_id> [movement] [facing]` to add a source to a world rule. Repeat with another source to add it to the same rule. Matches include entity IDs such as `minecraft:cow`, categories such as `category:monster`, quoted ID patterns such as `"minecraft:zomb*"`, `*mob`, and `*`. Precedence follows that order. Longer literal portions take priority among wildcard patterns, followed by alphabetical order.

Rules apply to currently loaded and newly loaded entities, including with random mode off. Individual settings take priority. Use `/aiswap overlay inherit <entity_uuid>` to resume inheritance. Use `/aiswap rule overlay list` to inspect the rules and `/aiswap rule overlay remove <match> [source_id]` to remove one source or an entire rule.

Use `/aiswap rule overlay native <match> <true|false> [native_movement] [native_facing]` to keep native AI for a matching rule. Configure it before adding the first source to keep the host's current target and memories. Per-entity native settings take precedence. Use `/aiswap overlay native inherit <entity_uuid>` to resume inheriting the rule's native settings.

Use `/aiswap overlay target <entity_uuid> <source_id|native|none|inherit>` or the source menu to choose one attack target authority. Use `/aiswap rule overlay target <match> <source_id|native|none>` for an overlay rule. `native` selects enabled native AI, `none` restores independent targeting, and `inherit` restores the entity's rule setting. Followers clear the shared target when the authority loses it and use their own attack timing and range.

## Borrowed behavior

For mob AI, the server runs the source mob's native AI. The host follows its movement, rotation, and targeting. Melee attacks play an animation the host supports, such as an iron golem raising its arms while using zombie AI. Attacks deal damage once. Projectiles and direct damage are attributed to the visible host.

The client adapts actions such as drawing a bow, using items, sneaking, resting, and some mob-specific poses to the host model. With action mapping, a sheep using horse AI lowers its head to eat, and a goat using ghast AI lowers its head while charging. Items shown in the host's hands are visual and independent of its equipment. A charging guardian AI draws a beam from the host to its target. Some actions use particles or sounds when the host lacks the corresponding limbs. Custom mod animations require compatible model support.

Four non-mob sources provide movement behavior:

| Source | Behavior |
| --- | --- |
| `minecraft:shulker_bullet` | Tracks a nearby living entity. |
| `minecraft:eye_of_ender` | Moves toward a stronghold. |
| `minecraft:experience_orb` | Moves toward a nearby player. |
| `minecraft:trident` | Mimics Loyalty by returning to the host's owner or the player who assigned the AI. For automatic assignments on an ownerless host, it can return to a nearby player. |

These sources steer movement while the host keeps its own pickup, collision, fuse, and despawn behavior. Assignments are saved with the host, and the AI is recreated when its chunk reloads. If borrowed AI fails at runtime, the server logs the error and restores the entity's native AI.

## World rules

Run `/aiswap rule` to view the settings. Run a rule without its value to query it. Settings are saved with the world and apply across dimensions.

| Rule under `/aiswap rule` | Default | Behavior |
| --- | --- | --- |
| `animationRedirect <true\|false>` | `true` | Prefer automatic bone mapping based on model part names and hierarchy. Actions without compatible bones use action mapping. |
| `muteAiAmbientSounds <true\|false>` | `true` | Mute periodic ambient sounds from the AI source. Host sounds and AI action sounds, such as a creeper's fuse, still play. |
| `showAiNames <true\|false>` | `false` | Show the borrowed AI source above the entity using it. |
| `showAiInterruptMessages <true\|false>` | `false` | Notify nearby players in chat when a mob falls back to its native AI after an error. |
| `minimumAttackDamage <damage>` | `1` | Set the minimum attack damage attribute read by borrowed AI (0–2048). A missing host attribute counts as 0. |
| `projectileSteeringOnly <true\|false>` | `true` | Let AI turn fireballs, wither skulls, wind charges, and similar projectiles while preserving their native speed, collision, and bounce behavior. The projectile keeps its current heading when the AI provides no direction. Disable this rule to let AI override its velocity. |
| `projectileAiSeconds <seconds>` | `10` | Limit how long projectiles, including eyes of ender, can borrow AI. Use `0` to disable the limit. |
| `droppedItemAiSeconds <seconds>` | `10` | Limit how long dropped items can borrow AI. Use `0` to disable the limit. |
| `skipSpawnedObjectAI <true\|false>` | `true` | When borrowed AI on a projectile or dropped item spawns another projectile or dropped item, skip automatic assignment for the new entity. This can prevent repeated spawning even when both time limits are disabled. |

The time limits apply to manual and automatic assignments and count from the initial assignment at 20 game ticks per second. Changing the AI source or reloading a chunk preserves the elapsed time. After expiry, the entity returns to native behavior and skips future automatic assignments. It can still receive AI manually.

## Random AI

| Command | Behavior |
| --- | --- |
| `/aiswap rule randomMode off` | Disable random assignments and restore entities with automatically assigned AI. This is the default. |
| `/aiswap rule randomMode swap` | Randomly pair eligible types and have each pair trade AI. An unpaired type keeps its native AI. |
| `/aiswap rule randomMode shuffle` | Give each eligible entity type an equally likely draw from the available AI sources. A type can draw its own AI, and multiple types can draw the same source. |
| `/aiswap rule reroll` | Draw new assignments in the current mode. Running this while randomization is off enables shuffle mode. |
| `/aiswap rule rerollDays <days>` | Reroll automatically at the specified interval while randomization is active. Defaults to `0` (disabled). |
| `/aiswap rule includeNoAI <true\|false>` | Include entity types without usable native AI. Both modes give these entities an equally likely draw from the available sources. Defaults to `false`. |
| `/aiswap rule splitItems <true\|false>` | Draw separately for each dropped item ID, such as cobblestone and dirt. Requires `includeNoAI` and defaults to `false`. |
| `/aiswap rule perEntity <true\|false>` | Draw independently for each entity UUID. Both modes give each eligible entity an equally likely draw. Defaults to `false`. |

Random assignments are determined by the world seed and reroll count and survive save reloads. Rule changes and rerolls update loaded entities. The current assignments also apply as entities spawn or load. Manual assignments take priority, including a manual choice to restore native AI. Random assignment excludes players, individual parts of multipart entities, and mobs with the `NoAI` tag.

Scheduled rerolls use the Overworld day-night clock, with 24,000 ticks per day. Sleeping or setting the time forward advances the timer. Pausing the clock pauses the timer. Enabling scheduled rerolls or random mode, changing the interval, or rerolling manually restarts the countdown. Progress is saved with the world.

### Blacklists and overrides

| Command | Behavior |
| --- | --- |
| `/aiswap rule entityBlacklist add minecraft:creeper` | Exempt creepers from automatic assignment. Other entities can still receive creeper AI. |
| `/aiswap rule aiBlacklist add minecraft:creeper` | Exclude creeper AI from automatic draws. Creepers can still receive other AI. |
| `/aiswap rule override set minecraft:cow minecraft:zombie` | Assign zombie AI to cows before per-type, per-item, or per-entity draws. |
| `/aiswap rule override set *mob minecraft:zombie` | Assign zombie AI to all eligible mobs, including modded mobs. |
| `/aiswap rule override set * minecraft:zombie` | Assign zombie AI to all eligible entities, including dropped items and projectiles. |

Each of `entityBlacklist`, `aiBlacklist`, and `override` supports `list` and `remove` under `/aiswap rule`. To remove an override, pass the same entity ID, `*mob`, or `*` used to set it. For a blacklist, pass the listed entity or AI source ID. Changes update loaded entities and are saved with the world. These rules take effect while random mode is enabled.

Blacklists take priority over overrides. Entity IDs take precedence over `*mob`, followed by `*`. An override can assign AI to a type without native AI even with `includeNoAI` disabled, or pin a type to its own native AI. Swap mode pairs the remaining types that can serve as both hosts and sources. A type whose AI is blacklisted can still draw from the allowed sources. An override with a blacklisted source falls back to a lower-priority override if one applies, then to random assignment. It takes effect again when its source is allowed.

### Random aggression

Use `/aiswap rule randomAggroChance <percent>` to set a chance between 0 and 100. Each entity that can run mob AI is sampled by UUID, so the outcome survives reloads. When idle, selected entities target the nearest visible attackable creature within 16 blocks, including eligible players and other mobs. Allies and owners are skipped. The current AI decides whether and how to attack.

This rule applies to both native and borrowed mob AI and works independently of random AI assignment. The default is `0`. Setting it back to `0` clears targets assigned by this rule.

## Build

From the repository root, build with JDK 25.

```bash
(cd versions/26.1.2 && ./gradlew build)
(cd versions/26.3 && ./gradlew build)
(cd versions/26.3-Fabric && ./gradlew build)
```

In Windows Command Prompt or PowerShell, enter the version directory and run `.\gradlew.bat build`. Each project writes `aiswap-<loader>-<minecraft>-<mod-version>.jar` to its own `build/libs/` directory. The Fabric artifact is `aiswap-fabric-26.3-1.3.2.jar`. Run `./gradlew runClient` or `./gradlew runServer` from the version directory for development.

Each project under `versions/` has its own Gradle wrapper, loader configuration, source code, and mixins. All three builds compile the random assignment policy in `common/src/main/java` and include the translations in `common/src/main/resources`. The version projects provide registry IDs, generate seeded rolls, and handle saved data. GitHub Actions builds and uploads a separate JAR for each version and loader.

The Fabric 26.3 build includes deferred donor cleanup during chunk updates, hidden donor portal restrictions, and chunk diagnostics from the upstream 26.3 fixes. Diagnostics are enabled by default; add `-Daiswap.chunkDiagnostics=false` to the JVM arguments to disable them.

With Lithium or C2ME installed, Fabric skips diagnostics that inspect vanilla chunk method internals, since these mods replace that code. Deferred AI cleanup, portal restrictions, and assignment diagnostics remain enabled. Setting `-Daiswap.chunkDiagnostics=false` also skips the internal diagnostic mixins at load time.

## License

AISwap source code is licensed under the [Mozilla Public License 2.0](LICENSE) (`MPL-2.0`). The NeoForged MDK template's MIT notice is in [TEMPLATE_LICENSE.txt](TEMPLATE_LICENSE.txt).
