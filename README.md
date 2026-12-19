# CustomLoadingScreen

## JSON configuration
Custom loading screens are defined with JSON files. See the documentation and examples:

- [Chinese documentation](docs/JSON_CONFIG.md)
- [English documentation](docs/JSON_CONFIG_EN.md)
- [Example configs](docs/examples)

Leave `general.screen_config` empty in `config/customloadingscreen.cfg` to keep the vanilla/Forge loading screen.

While entering a world, CLS replaces the in-game loading screen with a terrain screenshot slideshow (`general.world_loading_screen=true`, enabled by default); set it to `false` to keep Forge's original loading screen. Point `general.world_loading_background` at your own images, for example `config:backgrounds/#.png` after placing `1.png`, `2.png`, ... into `config/customloadingscreen/backgrounds/`.

Optionally, the `animation` category in the same config plays a full-screen frame intro before the loading screen (SplashAnimation-style, no extra mod needed).

## Building from scratch
Clone this repository into an empty folder

    git clone https://github.com/AlexIIL/CustomLoadingScreen.git
    cd CustomLoadingScreen

If you are on linux, run:

    ./setupWorkspace build
    
Otherwise you need to run:

    ./gradlew setupCIWorkspace
    ./gradlew build
    
The build jar files will be in /build/libs.
  
## Contributing
Fork this repository

Clone the forked repository into an empty folder

If you are on linux run

    ./setupWorkspace
    
Otherwise you need to run

    ./gradlew setupDecompWorkspace
    
If you use eclipse...

    ./gradlew eclipse
    
If you use Idea...

    ./gradlew idea
