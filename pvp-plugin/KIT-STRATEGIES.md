# PvP Kit Strategies

## Scope

This document defines the durable strategic identity of the PvP plugin's seven
kit categories. It is written for players, trainers, bot maintainers, and future
kit maintainers. The target is Java Edition PvP that remains close to familiar
vanilla practice while fitting finite-resource rounds with a default time limit
of ten minutes.

This is a strategy specification, not an inventory manifest or a claim that one
universal community ruleset exists. Several named PvP categories vary between
servers, game versions, and competitive communities. The goals here are:

- Preserve a recognizable combat identity for each category.
- Give every resource a reason to exist and a meaningful opportunity cost.
- Reward Java combat fundamentals before specialized tricks.
- Avoid balance assumptions based on unlimited healing, ammunition, blocks, or
  utility.
- Keep advice useful when individual item counts or enchantment levels change.

The current implementation uses a configurable match time limit. References to
a ten-minute round describe the repository default, not an immutable constant.

## Sources of Truth

Use the following precedence when documentation and runtime behavior differ:

1. The deployed Minecraft Java Edition, Paper, and plugin versions determine
   what the server can actually execute.
2. `src/main/java/io/github/la/pvp/kit/KitManager.java` is the technical source
   of truth for current items, slots, armor, enchantments, effects, quantities,
   and required arena type.
3. `src/main/java/io/github/la/pvp/match/MatchManager.java` and
   `src/main/java/io/github/la/pvp/listener/ProtectionListener.java` are the
   technical sources of truth for match outcomes, placement permissions,
   damage gates, arena boundaries, and cleanup behavior.
4. `src/main/resources/config.yml` is the source of truth for configurable
   timing and bot tuning at deployment time.
5. `src/main/java/io/github/la/pvp/bot/BotManager.java` describes implemented
   bot decisions. This document describes their training purpose, not an
   additional behavior contract.
6. This file is the source of truth for intended strategic identity and
   maintenance direction only.

Never copy exact quantities from this document into code. Never update this
document merely to mirror a quantity change unless that change alters a kit's
identity or resource-management model.

## Global Match Rules

- A normal round begins after the configured countdown. Damage and item use are
  gated during the countdown by the match implementation.
- The repository default round limit is ten minutes. At timeout, the current
  implementation compares current health; greater current health wins and
  equal current health produces a draw. This is not a total-damage score.
- Death, leaving the arena, quitting, or forfeiting can decide a round before
  timeout as implemented by `MatchManager`.
- Each player starts from the same selected kit. Strategy assumes a mirror
  match unless a future mode explicitly says otherwise.
- Inventory resources are finite. There is no strategic assumption of refills
  during a round. Any recovery of projectiles, buckets, or placed utility must
  be legal in the current runtime and should not be assumed across versions.
- Item dropping is disabled. Placement and breaking are allowlisted by kit;
  only tracked match-owned blocks can be broken, and tracked blocks and entities
  are arena state rather than permanent world edits.
- Explosion damage is restricted to the dedicated crystal category and arena.
  Explosion block damage is currently disabled so the practice surface remains
  stable.
- UHC, ranged, mace, and crystal use category-specific arenas. Axe Shield,
  Netherite Pot, and SMP use general arenas. Geometry is part of matchup
  strategy but must not replace the kit's core identity.
- Hunger, regeneration, invulnerability frames, attack cooldowns, shields,
  projectiles, armor, potion effects, explosions, and weapon attributes follow
  the deployed Java/Paper behavior except where plugin code explicitly changes
  or gates them.
- A sound ten-minute plan reserves enough health and positioning resources to
  survive the final exchange. Stalling is not itself a win condition because
  timeout compares current health.

## Terminology

- **Opening:** The first intentional sequence after the countdown, including
  hotbar setup, effect activation, initial spacing, and information gathering.
- **Neutral:** A state in which neither player has a reliable immediate hit,
  trap, height conversion, or forced heal.
- **Advantage:** A temporary state in which one player can safely continue
  pressure, deny recovery, or convert position into damage.
- **Disadvantage:** A state in which survival, escape, or damage limitation is
  more valuable than contesting the next hit.
- **Reset:** A deliberate return toward neutral to heal, restore an effect,
  reorganize the hotbar, or break an opponent's pressure sequence.
- **Tempo:** Who is forcing the next decision. Tempo is not identical to current
  health or total remaining resources.
- **Trade:** An exchange in which both players spend health, durability,
  consumables, or position. A good trade improves the player's overall win
  probability, not merely the hit count.
- **Resource lead:** A known or estimated advantage in healing, ammunition,
  mobility, defensive items, blocks, or specialized explosives.
- **Cooldown discipline:** Attacking when the chosen weapon and tactical state
  justify it rather than clicking without regard to Java attack timing.
- **Spacing:** Managing distance and angle so one's own option is available
  while the opponent's preferred option is awkward or punishable.
- **Crosshair placement:** Holding aim where an opponent is likely to move or
  where a block, crystal, or projectile action must occur.
- **Attribute/Breach swap:** An advanced item-switch timing intended to interact
  with server-side attribute or Breach evaluation. It is version-dependent
  vanilla/Paper behavior and is not guaranteed to work on this server.
- **Pearl flash:** An advanced, tightly timed pearl and item-switch interaction
  practiced by some players. Its exact result depends on the deployed
  vanilla/Paper behavior, latency, and event handling; it is not guaranteed to
  work and must never be presented as a stable kit feature.

## Exploit Policy

The baseline policy is standards-near Java PvP: normal movement, sprint resets,
critical hits, shield use, weapon switching, hotbar switching, projectiles,
pearls, legal block placement, legal explosions, and legal potion use are part
of play when the selected kit supplies them.

Attribute/Breach swapping and pearl flash are consciously allowed for advanced
practice. Both must always be labeled **advanced, version-dependent
vanilla/Paper behavior**. Their availability and outcome are not guaranteed.
Players and maintainers must test them against the exact deployed versions and
configuration after upgrades. Failure of either interaction is not a balance
bug unless the project later implements and documents it as an explicit plugin
mechanic.

The following are outside the intended rules:

- Duplication, inventory desynchronization, or retaining items across matches.
- Escaping arena bounds, clipping through arena structures, or attacking a
  participant from outside the assigned match.
- Packet manipulation, macros, autoclickers, automated aiming, or other
  external automation.
- Deliberately exploiting a plugin bug to bypass countdown, damage, placement,
  resource, or opponent checks.
- Creating resources not supplied by the kit or legitimately produced by
  current vanilla/Paper behavior inside the round.

When a questionable interaction is found, reproduce it on the deployed server,
record exact versions and configuration, and decide explicitly whether to
allow, gate, or fix it. Do not infer policy from accidental runtime behavior.

## axe_shield

**Role.** A deliberate melee-control mirror centered on shield timing, axe
cooldowns, sword follow-ups, critical hits, and disciplined approach. Bow and
crossbow pressure prevent indefinite disengagement, but they support rather
than replace the axe-and-shield identity.

**Win condition.** Create a health lead through favorable fully
committed axe hits, punish predictable shield states, and preserve enough
defense to win the final close-range exchanges. If neither player dies, protect
current health before timeout without surrendering a safe finishing chance.

**Intended canonical loadout category.** Plain diamond armor; diamond axe and
sword; a shield; limited bow, crossbow, and arrow utility; and food for hunger.
There is no combat healing or mobility item. This is an axe-and-shield category,
not a sword-combo or unlimited ranged category. `KitManager` is the sole
technical source of truth for current slots and quantities.

**Opening.** Confirm shield access and the locations of both ranged weapons
before moving. Approach at an angle instead of walking into a drawn bow. Test
whether the opponent raises the shield early, holds it too long, or tries to
preempt every entry with an axe swing. Spend an opening arrow only when it
reveals a habit or creates a credible conversion.

**Neutral.** Stay near the edge of axe reach without committing to every
forward movement. Mix short entries, lateral movement, shield presentation,
and delayed attacks. The objective is to make the opponent choose between an
early shield, an early swing, and lost ground. Treat an unconfirmed ranged shot
as pressure, not free damage.

**Advantage.** After a clean hit or defensive read, keep an angle that denies a
straight retreat while allowing the axe cooldown to recover. Do not erase the
advantage with a weak follow-up. If the opponent is forced to eat, close enough
to threaten interruption but do not run through a prepared counter-hit.

**Recovery.** Reset behind distance, an angle, shield pressure, or a credible
ranged threat. Because the kit has no combat healing, preserving current health
is more valuable than taking a nominally even trade.

**Internal synergies.** Shield pressure creates hesitation for charged axe
hits. Bow and crossbow pressure make passive distance costly. Sword follow-ups
capitalize on an open opponent when the axe cooldown would be inefficient.

**Mirror counterplay.** Observe shield rhythm rather than assuming a fixed
pattern. Bait the raise, vary attack timing, use angle changes, and punish
opponents who always swing immediately after lowering the shield. Against bow
pressure, break line predictability and close on the opponent's recovery
window. Account for whether the opponent is loading the bow or crossbow and use
the corresponding recovery window.

**Resource management.** Count visible arrows and ranged shots for both players.
Do not exchange a limited arrow for shield durability or no positional gain by
default. With no combat healing, every avoidable hit remains relevant at
timeout.

**Common mistakes.** Holding shield without a plan; swinging before cooldown
and range align; jumping predictably for every critical attempt; chasing in a
straight line; overusing the sword into a ready shield; and wasting arrows on
shots that cannot create damage or position.

**Measurable drills.** Run repeated openings and record first clean hit, first
resource spent, and health after the first reset. In neutral-only rounds, count
charged hits landed versus weak or missed swings. In recovery drills, begin at
a health disadvantage and record successful resets without taking an immediate
axe hit. Review a set of rounds for arrows that produced no damage or positional
conversion.

**Bot behavior/limitations.** The current bot equips its shield, observes a
scripted shield-recovery state, alternates bow and crossbow pressure at range,
uses an axe against active shielding, and uses the sword otherwise. It is useful
for approach timing, basic shield pressure, and weapon-switch discipline. It
does not model a human's full shield-bait vocabulary, adaptive feints, or
long-horizon ammunition strategy.

## sword_pot

**Role.** Netherite Pot: fast sword pressure, speed and strength uptime, splash
healing execution, and sustained close-range decision making.
Its identity is explicitly netherite armor and netherite sword combat, not a
diamond NoDebuff substitute and not an unlimited-potion endurance mode.

**Win condition.** Build enough melee tempo that the opponent must heal under
pressure, then convert their healing window into additional damage or resource
advantage. Win the finite sustain race by combining efficient hits with safer,
more accurate healing.

**Intended canonical loadout category.** High-protection netherite armor; a
strong netherite sword suited to sustained melee; one speed potion; one strength
potion; individual splash-healing potions; and no pearls or golden apples.
`KitManager` is the sole technical source of truth for current slots,
quantities, enchantments, effect strength, and effect duration.

**Opening.** Activate speed only when it can cover meaningful combat time and
can be done without conceding the first hit. Establish a clean sword slot,
healing slots that can be reached in both movement directions. Use the first
engagement to read sprint-reset rhythm, strafe preference,
and whether the opponent heals early or greedily.

**Neutral.** Favor grounded movement, spacing, and attack timing that can begin
a controlled sequence. Speed improves options but does not excuse poor reach
judgment. Avoid turning every contact into a long trade; disengage when aim,
position, or current health makes the continuation unfavorable.

**Advantage.** Keep the opponent inside decision pressure without overextending
past the next sword timing. Track the direction they use to disengage and take
an intercepting angle. Deny a high-value heal through movement and timing rather
than relying on instant mobility.

**Recovery/healing.** Create lateral separation before splashing and aim the
heal for reliable self-application. Avoid helping the opponent with careless
placement. Restore speed or strength during a real lull rather than during a
reachable combat window.

**Internal synergies.** Speed supports spacing, chase, disengagement, and
accurate splash placement. Strength increases the value of clean pressure but
also raises the cost of bad trades. Splash healing enables a fast return to
neutral, and the sword is the conversion tool for all three effects.

**Mirror counterplay.** Track speed use and recognize when the opponent is
about to refresh it. Pressure predictable healing turns, but do not chase into
a prepared counter-combo. Change disengagement direction, delay some heals,
and punish opponents who refresh effects automatically. If both players are
low, accurate self-healing can be more valuable than one speculative hit.

**Resource management.** Treat every splash as both healing capacity and an
execution test. Record wasted, partial, and opponent-sharing splashes. Estimate
opposing heals from visible throws rather than assuming equal remaining
inventory. Do not waste the single speed or strength dose by drinking in a
reachable combat window.

**Common mistakes.** Calling the mode generic Pot instead of Netherite Pot;
trading indefinitely because healing remains; splashing while moving in a way
that reduces reliability; healing the opponent; losing hotbar orientation;
refreshing effects under pressure; and replacing attack timing with uncontrolled
clicking.

**Measurable drills.** Record splash self-heal reliability and opponent-sharing
errors over a fixed practice set. Measure time from disengagement decision to
completed heal and safe sword re-selection. Track first-hit conversion into a
multi-hit sequence, but also count sequences lost through over-chase. Finish
rounds while logging unused, wasted, and successfully converted healing.

**Bot behavior/limitations.** The current bot drinks its matching speed and
strength potions, uses the sword in melee, and throws real healing-potion
projectiles downward during emergency recovery. It is suitable for sustained
aim, spacing, heal-window pressure, and basic resource endurance. Effect
drinking is scripted and does not reproduce human hotbar errors, advanced combo
adaptation, or nuanced splash sharing.

## uhc

**Role.** A classic utility-combat category built around sword and ranged
fundamentals, temporary terrain control, hazard placement, and finite
golden-apple sustain. It rewards fast transitions between weapons, buckets,
webs, blocks, and movement.

**Win condition.** Convert terrain or utility control into repeatable damage,
then preserve the resulting health and healing lead. A successful trap is not
the goal by itself; the goal is damage, forced healing, denied movement, or a
safe reset created by that trap.

**Intended canonical loadout category.** Mixed high-tier armor; a diamond sword;
bow and crossbow options; arrows; water and lava buckets; cobwebs; building
blocks; and finite golden-apple healing. This server's category is
standards-near rather than a claim about one universal UHC kit. `KitManager` is
the sole technical source of truth for slots, quantities, armor composition,
and enchantments.

**Opening.** Map sword, ranged options, water, lava, webs, blocks, and healing
before moving. Establish initial cover only if it improves the first ranged
exchange without trapping your own movement. Probe whether the opponent favors
bow pressure, crossbow timing, immediate utility, or a direct sword entry.

**Neutral.** Use blocks and movement to alter lines of sight without creating a
permanent bunker. Bow pressure tests movement; crossbow readiness can threaten
a different release timing. Keep water available when fire or lava is still a
credible threat. Place webs and lava where movement is likely, not merely at
the opponent's current location.

**Advantage.** Convert slowed, burning, blocked, or poorly positioned movement
with the safest available damage source. Control the escape route before
chasing into your own web, lava, or cover. If the opponent uses water to solve
a hazard, use the resulting movement and timing constraint rather than
mindlessly adding more utility.

**Recovery/healing.** Break line of sight with legal placement and movement,
remove fire when possible, leave hostile web or lava safely, then eat. A reset
that consumes several scarce utility items may be worse than accepting one
controlled hit. Keep a clear route out of self-created terrain.

**Internal synergies.** Ranged pressure encourages predictable strafing;
blocks, webs, and lava can punish that path. Water counters fire and can change
movement. Crossbow readiness can hold a lane while the sword converts close
range. Golden apples let a player capitalize on a terrain-earned reset.

**Mirror counterplay.** Watch the opponent's selected item and the terrain near
both feet. Keep movement options that do not funnel through obvious web or lava
lanes. Use cover to force ranged repositioning. Do not waste water before the
opponent's lava threat is exhausted or irrelevant, and do not assume a placed
hazard remains recoverable under current server behavior.

**Resource management.** Divide arrows into information, pressure, and
conversion shots. Use blocks to improve angles or safety, not to consume time
without changing the fight. Count webs and bucket uses visibly. Preserve the
specific utility that answers the opponent's remaining threat. Healing should
follow a genuine reset because eating in open ranged sight can lose more than
it restores.

**Common mistakes.** Cycling items without acting; placing utility directly
under poor crosshair control; webbing or burning oneself; building cover that
removes one's own exit; firing at every visible target; abandoning a resource
lead to force sword melee; and treating blocks as unlimited.

**Measurable drills.** Track successful water responses to fire, self-caught
webs, and lava placements that lead to damage or forced pathing. Measure ranged
hit rate separately for open shots and shots created by terrain. In transition
drills, record time and slot errors when moving from ranged pressure to utility
to sword. At round end, classify each placed block as cover, path control,
recovery, or waste.

**Bot behavior/limitations.** The current bot can attempt water when burning,
place webs and lava at close range, alternate scripted ranged choices at longer
range, place simple wooden cover, and use its sword in melee. It provides useful
repetition for item transitions and obvious utility threats. It does not reason
about complex player-built terrain, sophisticated bucket recovery, long trap
sequences, inventory inference, or creative UHC routing like an experienced
human.

## mace

**Role.** A vertical burst category centered on creating height, aligning a
mace hit, surviving failed elevation attempts, and using a conventional weapon
when no safe vertical conversion exists.

**Win condition.** Turn vertical control into one or more high-value mace
conversions while denying the opponent's own landing alignment. When a smash is
not available, win enough grounded exchanges and resource trades to force a
predictable defensive route.

**Intended canonical loadout category.** High-protection netherite armor with
fall protection where configured; a Breach/Wind Burst-oriented mace; a backup
netherite axe; finite wind charges; finite pearls; and finite golden-apple
healing. The specialized mace arena provides vertical structures. `KitManager`
is the sole technical source of truth for quantities, slots, enchantments, and
armor.

**Opening.** Identify the nearest safe height route and the opponent's likely
counter-route. Do not spend vertical utility before the opponent's movement is
readable. Begin with enough lateral space to abort a poor launch. Keep the
backup weapon and healing reachable after landing.

**Neutral.** Threaten elevation without making every wind charge or pillar
approach automatic. On the ground, use the axe to contest space and make the
opponent move. Track both vertical and horizontal separation: height without
landing alignment is not advantage.

**Advantage.** Once airborne with a credible line, prioritize crosshair
placement and a safe landing plan over additional inputs. After a successful
burst, decide immediately whether Wind Burst or remaining momentum offers a
second conversion. If the opponent survives and escapes alignment, return to a
controlled state instead of forcing a blind follow-up.

**Recovery/healing.** Heal after breaking both line and immediate vertical
threat. Pillars can provide separation but can also expose a predictable route.
Pearls may recover position or escape a losing landing, but a pearl with no
safe destination can compound the disadvantage. Respect fall and landing risk
even with protective armor.

**Internal synergies.** Wind charges and arena elevation create mace
opportunities. Wind Burst may extend a successful vertical sequence according
to the deployed game behavior. Pearls alter horizontal or vertical access. The
axe handles grounded states, and healing rewards a clean disengagement after a
failed or completed aerial sequence.

**Mirror counterplay.** Move off the expected landing line, contest pillar
access, and punish the recovery after a missed smash rather than standing under
the attacker. Change direction late enough to matter but early enough to avoid
being trapped by arena edges. When the opponent has spent more elevation
resources, force them to prove a grounded plan.

**Resource management.** Treat each wind charge as an attempted conversion,
escape, or route change and record which purpose it served. Preserve pearls for
decisive access or recovery. Do not spend multiple vertical resources to rescue
an approach that no longer has alignment. A grounded axe hit can be a better
trade than an expensive speculative smash.

**Common mistakes.** Equating height with guaranteed damage; launching without
a landing plan; aiming only after descent begins; forcing the mace in grounded
neutral; repeating the same pillar route; spending wind charges faster than
the opponent spends defensive movement; and healing where an aerial opponent
can immediately convert.

**Measurable drills.** Record elevation attempts, aligned mace swings, landed
hits, misses, and safe landings as separate metrics. Practice fixed routes from
each arena pillar and measure whether the crosshair reaches the target before
the attack window. Review resource cost per landed mace hit. In defense drills,
count successful landing-line escapes followed by a punish or clean reset.

**Bot behavior/limitations.** The current bot attempts a mace melee action after
acquiring fall distance, can consume a wind charge to launch itself during a
scripted opportunity, may pearl across long distance, and otherwise uses its
axe. It can train basic landing movement and punish timing. It does not execute
the full set of human vertical routes, reliable Wind Burst chains, sophisticated
air control, or advanced swaps.

Attribute/Breach swapping and pearl flash are allowed in this category only as
**advanced, version-dependent vanilla/Paper behavior**. Neither is guaranteed
to function or to produce a particular outcome. Core balance and beginner
training must remain valid when both techniques fail or are unavailable.

## bow_crossbow

**Role.** A server-defined Ranged Practice category for aim, projectile timing,
ammunition selection, kiting, and closing-distance defense. It is not a
generally standardized tier-test mode and must not be represented as one.

**Win condition.** Build a health and position lead through efficient ranged
hits, use movement-control ammunition at high-value moments, and survive forced
melee without discarding the ranged plan. At timeout, current health matters,
so low-value ammunition spam is not a substitute for clean damage.

**Intended canonical loadout category.** High-protection netherite armor; a
power-oriented bow; a quick, piercing-oriented crossbow; standard and
movement-control arrows; a backup netherite sword; and finite golden-apple
healing. `KitManager` is the sole technical source of truth for ammunition
types, quantities, slots, enchantments, and armor.

**Opening.** Establish distance, identify the opponent's preferred strafe, and
decide which weapon supplies the first timing question. Do not spend special
ammunition before a likely hit or meaningful conversion exists. Keep the sword
and healing reachable because a pearl-free ranged kit must solve close range
through movement and melee readiness.

**Neutral.** Vary draw duration, release timing, movement direction, and weapon
presentation. Aim where movement is likely rather than reacting only to the
current model position. Use crossbow readiness to hold an angle and bow pressure
to contest sustained exposure. Maintain enough arena behind you to kite without
crossing the boundary.

**Advantage.** Convert a ranged hit by taking a better angle, denying a heal, or
forcing the opponent to cross another exposed lane. Movement-control arrows are
most valuable when they enable follow-up damage or a safe reset. Do not sprint
forward so aggressively that a ranged advantage becomes an unfavorable sword
trade.

**Recovery/healing.** Heal behind distance and directional uncertainty, not
merely after firing a shot. If pressured into melee, use the sword to create
separation before attempting to eat. Avoid backing toward the arena boundary;
an otherwise successful reset loses all value if it becomes out-of-bounds.

**Internal synergies.** Bow pressure shapes long movement paths. A ready
crossbow changes peek timing and can exploit a more committed line. A
movement-control hit makes later projectiles easier to align. The sword punishes
reckless entries, and healing preserves a ranged lead after a clean disengage.

**Mirror counterplay.** Avoid a fixed strafe period, vary peeks, and watch which
ranged weapon is currently presented. Close distance behind the opponent's
release and recovery rather than in a straight exposed run. Preserve health
when behind instead of trying to equalize with increasingly poor shots. At
close range, expect the backup sword and be ready to disengage again.

**Resource management.** Track standard and special ammunition separately.
Judge shots by expected hit quality, positional pressure, and what follows the
hit. Reserve movement-control ammunition for moments where reduced movement can
actually be converted. Do not assume fired arrows can be recovered. Healing is
finite and should protect a genuine ranged lead, not finance repeated careless
melee entries.

**Common mistakes.** Firing on a fixed rhythm; using only one ranged weapon;
aiming at the current position without lead; kiting into the boundary; spending
special arrows as ordinary probes; eating in a visible lane; and refusing to
draw the sword when the opponent has already reached melee.

**Measurable drills.** Record hit rate by bow, crossbow, standard ammunition,
and special ammunition. Separate unobstructed stationary, lateral-movement,
approaching, and retreating targets. Measure damage or forced-heal conversion
after a movement-control hit. Track boundary losses, melee entries survived,
and ammunition remaining at timeout or death.

**Bot behavior/limitations.** The current bot kites inside configured distance,
selects ranged attacks beyond close range, uses special ammunition while
available through its scripted selection, and switches to the sword in melee.
It is useful for repeated aim, chase, and anti-kite practice. Its projectiles
are created by bot logic rather than a complete simulation of human bow and
crossbow input, and its prediction, ammo planning, peeking, and adaptation are
necessarily limited.

## crystal

**Role.** Dedicated explosive placement and survival practice centered on
obsidian, end crystals, respawn anchors, totem management, close-range weapons,
and rapid risk evaluation. It belongs only in the dedicated crystal arena.

**Win condition.** Create an explosion geometry that threatens the opponent
more than oneself, convert totem pressure into a kill, and avoid giving the
opponent a symmetric detonation. Resource count alone does not win; safe,
repeatable placement and detonation do.

**Intended canonical loadout category.** Blast-aware netherite armor; sword and
axe backup weapons; end crystals and obsidian; respawn anchors and glowstone;
totems; pearls; and finite golden-apple healing. `KitManager` is the sole
technical source of truth for quantities, slots, protection distribution,
enchantments, and initial offhand state.

**Opening.** Confirm totem availability and establish safe hotbar transitions
among base block, explosive, detonation input, weapon, pearl, healing, and
offhand replacement. Read terrain before placing. Do not create an explosive
object that grants the opponent a safer detonation than it grants you.

**Neutral.** Control valid placement surfaces and keep crosshair movement small
and intentional. Use weapons to contest opponents who enter without a safe
explosive line. Preserve lateral movement and do not stand in geometry where a
single opponent placement threatens an immediate high-value explosion.

**Advantage.** After forcing a totem or major displacement, keep pressure while
respecting self-damage and the opponent's counter-placement. Replace the
offhand defense when needed before attempting a greedy finish. A weapon hit,
pearl angle, or second placement should extend a verified advantage rather than
obscure whether the first explosion succeeded.

**Recovery/healing.** Break explosive line, create distance from active threats,
restore the correct offhand, then heal. Do not eat while standing beside a valid
enemy placement. A defensive pearl should reach geometry that is safer from
both direct pursuit and immediate explosion, not merely farther away.

**Internal synergies.** Obsidian enables crystal placement. Anchors and
glowstone form a separate explosive sequence under valid dimension behavior.
Totems permit survival through otherwise lethal mistakes but are finite.
Weapons punish opponents focused on blocks or offhand transitions. Pearls
change angle, and healing stabilizes after a successful escape.

**Mirror counterplay.** Track the opponent's offhand and visible replacement
actions. Remove unsafe enemy crystals only when the detonation risk is
understood. Contest placement surfaces, vary vertical and lateral position, and
avoid mirroring the opponent from a more vulnerable side of the same explosion.
After a totem activation, expect either immediate pressure or an urgent reset.

**Resource management.** Track totems first, then explosive pairs and valid base
blocks. Anchor resources must be considered as a complete usable sequence, not
as independent stacks. Do not spend explosives when no safe detonation or
positional value exists. Preserve enough non-explosive combat and healing to
survive a round where placement becomes unfavorable.

**Common mistakes.** Ignoring self-damage geometry; leaving the offhand empty or
incorrect after a totem is consumed; placing before aiming at the detonation
point; tunnel vision on a crystal while the opponent uses a weapon; charging or
using anchors without verifying runtime behavior; and treating every available
base as safe.

**Measurable drills.** Record successful placements, successful detonations,
self-damage, opponent damage, and totem activations separately. Measure time
from a totem activation to a confirmed replacement. Practice fixed arena
positions and classify each as safe, trade-prone, or losing for both sides.
Review resource cost per opponent totem forced rather than only crystals used.

**Bot behavior/limitations.** The current bot equips a totem, searches for a
nearby crystal it considers safe to detonate, attempts crystal placement at
close range, alternates in anchor placement and detonation, may pearl over long
distance, and otherwise uses its sword. It can train basic placement pressure,
movement around explosives, and offhand awareness. Anchor execution is a
scripted bot approximation; it does not represent high-speed human explosive
sequences, all offhand mind games, or expert damage prediction.

## smp_op

**Role.** A broad modern endgame-SMP mirror combining sword pressure, axe versus
shield decisions, bow and crossbow pressure, shield/totem offhand management,
speed, strength, fire resistance, pearls, and golden-apple healing. It excludes
maces, crystals, and anchors so it remains distinct from those dedicated modes.

**Win condition.** Use the correct tool for the current defense, preserve
offhand safety, and convert mixed utility into a sustained health and resource
lead. The category rewards adaptation more than repeated use of any single
weapon.

**Intended canonical loadout category.** High-protection netherite armor; strong
netherite sword and axe options; enchanted bow and crossbow; shield and totems;
single speed, strength, and fire-resistance potions; golden apples and pearls;
and no mace or explosive package. `KitManager` is the sole technical source of
truth for current slots, quantities, effects, armor, and enchantments.

**Opening.** Establish speed and hotbar order only from a safe countdown or
post-countdown state allowed by the implementation. Identify shield, totem,
weapons, healing, and pearl transitions. Probe whether the opponent defaults to
shield, holds a totem early, or commits immediately to sword pressure.

**Neutral.** Use sword movement as the baseline, axe threat against shield
states, and ranged pressure against passive spacing. Presenting different
weapons should force decisions, not become empty slot cycling. Keep enough space
to change offhand without conceding a free hit.

**Advantage.** Match the conversion to the opponent's defense: maintain sword
pressure against open movement, challenge shield reliance with the appropriate
tool and timing, and punish long resets with ranged pressure. Pearl only when
the arrival state remains favorable. Force healing or offhand errors, then
continue with the safest weapon.

**Recovery/healing.** Decide whether the immediate need is damage prevention,
fast health, slower sustain, speed renewal, or distance. Shield can buy decision
time but does not replace a safe heal window. Totem selection protects against
lethal burst but gives up shield utility. Eat only with enough separation,
refresh effects only in a real lull, and restore the intended weapon and
offhand afterward.

**Internal synergies.** Sword pressure encourages shield use; axe pressure
challenges predictable shield defense. Ranged weapons and pearls add distance
and angle threats. Speed and strength support melee conversion, while fire
resistance limits the sword and bow's fire pressure. Shield and totem remain
mutually exclusive offhand priorities.

**Mirror counterplay.** Read the opponent's hand and offhand rather than
assuming their next option. Do not hold shield on a fixed rhythm against an axe,
and do not expose an empty defensive state while swapping to a totem. Punish
effect renewal and unsafe eating. Against mixed weapons, preserve a simple
movement plan and respond to the option actually presented.

**Resource management.** Totems, pearls, golden apples, ammunition, and each
single-dose effect solve different failure states. Count visible activations
and uses.
Do not spend a totem-equivalent defensive opportunity to protect trivial
damage. Preserve at least one route to survive a late burst, but avoid ending a
timeout loss with resources that could have safely improved current health.

**Common mistakes.** Treating the kit as sword-only; swapping weapons without a
read; holding shield into predictable axe pressure; selecting a totem too late
or keeping it selected when shield value is greater; wasting tipped arrows; and
pearl-arriving with the wrong weapon or offhand.

**Measurable drills.** Review each damage exchange and label the chosen weapon
as correct, defensible, or mismatched against the observed state. Measure
offhand transition errors, time to replace a consumed totem, and successful
heals under pressure. Track ranged resources and pearls by purpose and whether
they produced damage, denied recovery, enabled escape, or lost the exchange.

**Bot behavior/limitations.** The current bot maintains speed, strength, and
fire resistance; chooses a totem at low health and otherwise uses its shield;
uses ranged pressure at distance; may pearl over long distance; uses an axe
against a visible offhand shield; and otherwise uses its sword. Shared emergency
logic can use golden apples. This provides useful mixed-weapon and
offhand-recognition practice, but not human-quality inventory deception, full
healing judgment, or long-horizon resource adaptation.

Pearl flash is consciously allowed here as **advanced, version-dependent
vanilla/Paper behavior**. The interaction is not guaranteed. The stable identity
of this category must remain mixed endgame SMP combat even if a server update
changes or removes it.

## Maintenance Checklist

Use this checklist whenever Minecraft, Paper, plugin code, kit contents, arenas,
or competitive policy changes:

- Compare every registered kit ID and arena type in `KitManager` with this file.
- Confirm each intended loadout category still matches the actual item classes;
  do not duplicate exact quantities here.
- Verify the configured round limit and timeout resolution in `config.yml` and
  `MatchManager`.
- Verify placement, bucket, explosion, crystal, countdown, boundary, dropping,
  and block-breaking rules in `ProtectionListener` and `MatchManager`.
- Test attack cooldowns, shield behavior, weapon attributes, Breach, Wind Burst,
  pearls, potions, tipped arrows, crossbows, crystals, anchors, totems, and
  explosion damage on the exact deployed Java/Paper version.
- Re-test attribute/Breach swapping and pearl flash. Keep both labeled advanced
  and version-dependent; never convert observed success into a guarantee.
- Compare each bot summary with `BotManager`. Document meaningful strategic
  additions, but do not imply the bot performs actions that are not implemented.
- Test all kits against players and bots for finite-resource pacing over the
  full configured time limit, including timeout states.
- Check that the ranged-practice category is not marketed as a standardized
  tier-test mode.
- Check that Netherite Pot remains explicit in the sword-and-potion category's
  identity.
- Check that crystal/anchor combat remains isolated from the endgame SMP
  category.
- Record any intentional departure from vanilla/Paper behavior in code and in
  the relevant global rule before relying on it for balance.
- Run the repository's normal build and tests after code changes. Documentation-
  only edits do not replace runtime verification after version upgrades.
- Confirm with a heading-level check that all seven IDs remain present exactly
  once as kit headings.

## Sources and Links

Repository sources:

- [`KitManager.java`](src/main/java/io/github/la/pvp/kit/KitManager.java)
- [`PvpKit.java`](src/main/java/io/github/la/pvp/kit/PvpKit.java)
- [`MatchManager.java`](src/main/java/io/github/la/pvp/match/MatchManager.java)
- [`ProtectionListener.java`](src/main/java/io/github/la/pvp/listener/ProtectionListener.java)
- [`BotManager.java`](src/main/java/io/github/la/pvp/bot/BotManager.java)
- [`GeneratedArenaBuilder.java`](src/main/java/io/github/la/pvp/arena/GeneratedArenaBuilder.java)
- [`config.yml`](src/main/resources/config.yml)

External references:

- [Minecraft Wiki: Java Edition](https://minecraft.wiki/w/Java_Edition)
- [Minecraft Wiki: Damage](https://minecraft.wiki/w/Damage)
- [Minecraft Wiki: Shield](https://minecraft.wiki/w/Shield)
- [Minecraft Wiki: Mace](https://minecraft.wiki/w/Mace)
- [Minecraft Wiki: Bow](https://minecraft.wiki/w/Bow)
- [Minecraft Wiki: Crossbow](https://minecraft.wiki/w/Crossbow)
- [Minecraft Wiki: Ender Pearl](https://minecraft.wiki/w/Ender_Pearl)
- [Minecraft Wiki: End Crystal](https://minecraft.wiki/w/End_Crystal)
- [Minecraft Wiki: Respawn Anchor](https://minecraft.wiki/w/Respawn_Anchor)
- [Paper documentation](https://docs.papermc.io/paper/)
- [Paper reference documentation](https://docs.papermc.io/paper/reference/)

External references explain versioned mechanics; they do not override deployed
server behavior or the repository sources of truth listed above.
