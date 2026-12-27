[<img alt="Minecraft: 1.21.1" src="https://img.shields.io/badge/minecraft-1.21.1-4e4e4e?style=flat-square"/>](https://www.minecraft.net/)
[<img alt="Mod Loader: NeoForge" src="https://img.shields.io/badge/loader-neoforge-d7742f?style=flat-square"/>](https://neoforged.net/)
[<img alt="Curse Forge" src="https://cf.way2muchnoise.eu/1889714.svg?badge_style=flat"/>](https://www.curseforge.com/minecraft/mc-mods/skillcasting)

<a href="https://discord.gg/TRzEdrndM2"><img src="https://img.shields.io/discord/1104430139275743293.svg?label=&amp;logo=discord&amp;logoColor=ffffff&amp;color=7389D8&amp;labelColor=6A7EC2&amp;style=for-the-badge" alt="" width="129" height="28" /></a>

# Skillcasting

[Curseforge Page](https://www.curseforge.com/minecraft/mc-mods/skillcasting)

Library providing a unified framework for ARPG-style Skillcast abilities, used by [Iron's Spells 'n Spellbooks](https://www.curseforge.com/minecraft/mc-mods/irons-spells-n-spellbooks).

## Dependency Setup
Add the maven and the dependency to your `build.gradle`. Skillcasting also needs [Player Animator](https://modrinth.com/mod/playeranimator).

```groovy
repositories {
    maven {
        name = "Iron's Maven - Release"
        url = "https://code.redspace.io/releases"
    }
    maven {
        name = "Iron's Maven - Snapshots"
        url = "https://code.redspace.io/snapshots"
    }
    maven {
        name = "KosmX's Maven"
        url = "https://maven.kosmx.dev/"
    }
}

dependencies {
    implementation "io.redspace:skillcasting:${skillcasting_version}"
    implementation "dev.kosmx.player-anim:player-animation-lib-forge:${player_animator_version}"
}
```

Versions read `<minecraft>-<major>.<minor>.<patch>`. A change that breaks the API raises the major version.

## General

If you love the mod and would like to help support its ongoing development consider becoming a patron

<a href="https://www.patreon.com/Iron431"><img src="https://shields.io/badge/-Patreon-f86754?style=for-the-badge&amp;logo=patreon&amp;logoColor=white" alt="" width="106" height="28" /></a>
<a href="https://bmc.link/iron431"><img src="https://shields.io/badge/-Buy%20Me%20a%20Coffee-FFDD00?style=for-the-badge&amp;logo=buymeacoffee&amp;logoColor=white" alt="" width="162" height="28" /></a>

## License & Use
We reserve all rights. The points below outline what you can, cannot and must do when dealing with the
contents of this repository.

### You CAN
* Use this mod in a modpack.
* Write your own code that uses this code as a dependency (such as addons or datapacks).
* Submit Pull Requests to this repository.
* Fork and modify the code as long as modifications are not distributed publicly.

### You CANNOT
* Use or redistribute ANY assets of this mod, even for personal use.

### Disclaimer
<sub> 
THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
</sub>
