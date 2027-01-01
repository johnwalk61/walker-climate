# Climate ☁️
<p align="center">
<img width="100" height="100" alt="ic_playstore" src="https://github.com/user-attachments/assets/2f3e9b3f-6d22-48f4-af5c-91d9a1723258" />
<img width="350" alt="image" src="https://github.com/user-attachments/assets/babf6b39-5634-406b-9ecd-1cad2e61276b" />
</p>

An immersive weather app for Android built with Material 3 Expressive, by WalkerWare. Integrates with Walker Island and Walker Info.

<p align="center">
  <a href="https://github.com/johnwalk61/walker-climate/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/johnwalk61/walker-climate?style=for-the-badge&logo=android&logoColor=%23fff&labelColor=%2348C&color=%2348C"></a>
  <a href="https://github.com/johnwalk61/walker-climate/issues/new?template=bug_report.yml"><img alt="Report a bug" src="https://img.shields.io/badge/Report-a%20bug-2a6?style=for-the-badge&logo=openbugbounty&logoColor=%23fff&labelColor=%232a6"></a>
  <a href="https://github.com/johnwalk61/walker-climate/issues/new?template=feature_request.yml"><img alt="Request a feature" src="https://img.shields.io/badge/Request-a%20feature-a26?style=for-the-badge&logo=apachespark&logoColor=%23fff&labelColor=%23a26"></a>
</p>

<p align="center">
<img width="33%" alt="rain" src="https://github.com/user-attachments/assets/127d1708-31f1-4b7b-9636-a9528b26dd15" />
<img width="33%" alt="snow" src="https://github.com/user-attachments/assets/f644e2b3-6a3e-4cfb-80e9-96e73dd4c7e8" />
<img width="33%" alt="hot" src="https://github.com/user-attachments/assets/b6efce06-17a0-410c-8b2c-90c4d6f44537" />
</p>


<p align="center">
<a href="https://github.com/johnwalk61/walker-climate/tree/main/scenes"><img width="45%" alt="scenes" src="https://github.com/user-attachments/assets/d0b9412a-c3ef-450b-a826-f2af35f2dbe1" /></a>
</p>


## Navigation

- [Forecast sources](#forecast-sources)
- [Essentials integration](#essentials-integration)
- [Screenshots](#screenshots)
- [Building](#building)
- [Contributing](#contributing)
- [Credits](#credits)


## Forecast sources

Overcast reads from the source you choose in settings. API keys are kept on the device.

| Source | API key | Notes |
| --- | --- | --- |
| Open-Meteo | No | Default. Forecast model can be pinned (ECMWF IFS HRES 0.1°, ECMWF IFS 0.25°, GFS, ICON, UK Met Office and others). |
| MET Norway (Yr) | No | |
| US National Weather Service | No | United States only. |
| IMGW-PIB | No | Poland only. Station measurements and official warnings (in Polish) from IMGW, on top of the Open-Meteo forecast. |
| Pirate Weather | Yes | |
| Tomorrow.io | Yes | |
| Visual Crossing | Yes | |
| OpenWeatherMap | Yes | |
| WeatherAPI.com | Yes | |
| The Weather Channel | Yes | Weather Company key. Free keys for personal weather station owners may only cover the daily forecast; current conditions and hourly are filled from it when not included. |
| Yandex Weather | Yes | Free key for personal, non-commercial use. Today and tomorrow only, 30 requests a day. No humidity or pressure. Yandex requires its attribution. |

NWS, IMGW-PIB, Pirate Weather, Visual Crossing and WeatherAPI.com bring their own weather alerts. The other sources use official warnings from the [FOSS Public Alert Server](https://alerts.kde.org). Not every region is covered.

## Custom icons

Weather icons can be replaced with your own by importing a zip file. See the [icon pack guide](docs/ICON_PACKS.md) for the file names and format.

## Essentials integration

Overcast is a Dynamic Island provider for [Essentials](https://github.com/johnwalk61/walker-island). Essentials binds to Overcast's island service once the user enables it there, and Overcast pushes its own icons, text and the expanded view.

- The service is declared with the `island provider` action and only accepts the Essentials package.
- The compact pill and line are sent as data; the expanded view is rendered by Overcast and embedded by Essentials.
- Island options (when to show, alert peeks, effects) live in Overcast's settings.

## Weather for other apps

Launchers, widgets and watch apps can read the weather, forecast, warnings and icons from Overcast once you allow it. See the [weather API](docs/WEATHER_API.md) to add it to your app.

Apps that support Gadgetbridge's weather broadcast work too. Turn them on in Settings, under Location and sources.

## Screensaver

Two dream variants (Classic and Big temp + time) with a dozen sky scenes. Double-tap speaks the time and temperature plus a short weather brief — the in-app AI brief verbatim when cached, or a composed fallback (condition, wind, today's high/low; urgent alerts first) — switchable with the **AI brief / Full brief** pill at the top, beside a bright **DND** toggle (Priority mode, so your priority callers still get through). An optional seasonal particle layer (snow, petals, sun motes, leaves by season, with Capsule-style physics) drifts behind the clock, and the whole block slowly orbits ±12dp every few minutes to spare OLED panels from burn-in.

## Screenshots

<table>
<tr>
<td><img width="240" alt="Overcast screenshot 1" src="docs/screenshots/01.jpg" /></td>
<td><img width="240" alt="Overcast screenshot 7" src="docs/screenshots/07.jpg" /></td>
<td><img width="240" alt="Overcast screenshot 2" src="docs/screenshots/02.jpg" /></td>
<td><img width="240" alt="Overcast screenshot 8" src="docs/screenshots/08.jpg" /></td>
<td><img width="240" alt="Overcast screenshot 3" src="docs/screenshots/03.jpg" /></td>
<td><img width="240" alt="Overcast screenshot 9" src="docs/screenshots/09.jpg" /></td>
<td><img width="240" alt="Overcast screenshot 4" src="docs/screenshots/04.jpg" /></td>
<td><img width="240" alt="Overcast screenshot 10" src="docs/screenshots/10.jpg" /></td>
<td><img width="240" alt="Overcast screenshot 5" src="docs/screenshots/05.jpg" /></td>
<td><img width="240" alt="Overcast screenshot 6" src="docs/screenshots/06.jpg" /></td>
<td><img width="240" alt="Overcast screenshot 11" src="docs/screenshots/11.jpg" /></td>
<td><img width="240" alt="Overcast screenshot 12" src="docs/screenshots/12.jpg" /></td>
<td><img width="240" alt="Overcast screenshot 13" src="docs/screenshots/13.jpg" /></td>
<td><img width="240" alt="Walker Climate home with AI weather brief" src="docs/screenshots/14.jpg" /></td>
<td><img width="240" alt="Walker Climate screensaver with DND and brief controls" src="docs/screenshots/15.jpg" /></td>
</tr>
<tr>
<th>&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;</th>
<th>&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;</th>
<th>&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;</th>
<th>&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;</th>
<th>&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;</th>
<th>&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;</th>
<th>&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;</th>
<th>&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;</th>
<th>&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;</th>
<th>&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;</th>
<th>&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;</th>
<th>&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;</th>
<th>&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;</th>
</tr>
</table>


## Building

You need Android Studio with a recent Android SDK (the project compiles against API 37.1) and JDK 21.

```bash
git clone https://github.com/johnwalk61/walker-climate.git
cd Overcast
./gradlew assembleGithubDebug
```

The debug APK is written to `app/build/outputs/apk/github/debug/`.

## Contributing

Bug reports, feature requests and pull requests are welcome. Use the [issue templates](https://github.com/johnwalk61/walker-climate/issues/new/choose) to report a problem or suggest something.

Please read the [code of conduct](CODE_OF_CONDUCT.md) and the [security policy](SECURITY.md) before contributing.

## Credits

- [Open-Meteo](https://open-meteo.com) for the default forecast and geocoding data
- [FOSS Public Alert Server](https://alerts.kde.org) for official weather warnings worldwide
- Everyone behind the other forecast sources listed above.

## License

[MIT](LICENSE)


<p align="center">
</p>

