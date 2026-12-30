# RecXMC ItemGuard 1.2.0

Paper 1.21.11 / Java 21 plugin source.

## Commands
- `/itemban <item>`
- `/itemunban <item>`
- `/itemlimit <item> <amount>`
- `/enchantlimit <enchantment> <level>`
- `/enchant ban <enchantment>`
- `/enchant unban <enchantment>`
- `/potionlimit <potion_name> <level>`

All commands require `recxmc.itemguard.admin` (default: OP).

Potion limits use effect levels starting at 1. For example, `/potionlimit strength 1`
downgrades brewed Strength II base potions to Strength I and clamps custom potion effects.

Build with Java 21 and Gradle:
`gradle clean build`

The JAR is generated in `build/libs/`.
