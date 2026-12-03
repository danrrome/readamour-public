![Readamour: an open book in the lavender interface palette](art/readamour.svg)

# Readamour

Readamour is an EPUB reader for Android, designed first for BOOX devices. Select a word or passage to translate it in context using your own OpenAI key.

**Android Personal 0.1.9 · Under active development**

## What you can do

- Import EPUBs, arrange books into groups and edit their metadata and covers.
- Keep reading position and typography settings separately for each book.
- Navigate the table of contents and search inside a book.
- Save text bookmarks and return to the exact passage after changing the font.
- Keep words and phrases separately from bookmarks, including entries saved without a translation.
- Choose the interface and translation languages independently.

<img src="art/library-0.1.9.png" width="600" alt="Readamour Personal 0.1.9 showing three compact book cards from left to right in the English Android interface">

*Unedited capture from signed Personal 0.1.9 in an Android emulator, showing three generated English EPUB layout samples.*

<details>
<summary>Settings window preview</summary>

<img src="art/settings-0.1.9.png" width="420" alt="Readamour Personal 0.1.9 showing a visible rounded lavender outline around App settings in the English Android interface">

The bottom navigation has a stronger top divider, with icons centered between the divider and the bottom edge and labels aligned beneath them. Settings, search, contents, bookmarks, input dialogs and dropdown menus share a visible outline. This unedited preview was captured from the signed Personal 0.1.9 build in an Android emulator.

</details>

<details>
<summary>Touch feedback preview</summary>

<img src="art/press-0.1.9.png" width="600" alt="A real pressed Books tab in Readamour Personal 0.1.9 with a lavender highlight and stronger divider above navigation">

Buttons, icons, menus and tappable cards briefly darken and shrink on touch. Quick taps keep a short visible highlight without delaying their action. This is an unedited held-press frame from the signed English Android release.

</details>

## Get started

Download [Readamour Personal 0.1.9](https://github.com/danrrome/readamour-public/releases/download/v0.1.9/readamour-0.1.9-personal.apk) from [Releases](https://github.com/danrrome/readamour-public/releases/tag/v0.1.9) and install it on Android 8 or later.

Books use their original fonts, headings, emphasis and paragraph styling by default. In **Reading settings**, turn **Original book styling** off to choose custom fonts and spacing. Font size, side margins and reading mode remain available in either setting. Previous custom values are retained for manual mode. Changing typography or page width recalculates page boundaries.

New installations start in English. You can choose another interface language in **App settings**. Updates retain your saved interface and translation language choices.

## Use your own OpenAI key

1. Open **App settings**, enter your OpenAI key and save it.
2. Open an EPUB and select a word or passage.
3. Choose translation, review the result and save a word or phrase if you want to keep it.

The Personal application sends requests directly to OpenAI. Requests require internet access and are charged to your OpenAI account. Readamour supplies the model, instructions and context rules. There is no model picker, server address or setup code to enter. Keys are encrypted using Android Keystore and excluded from system backup and book exports. No provider key is included in the application or source. Local reading and bookmarks do not require a key.

Install updates over the same application to retain books, reading settings, positions, bookmarks, saved words and the entered key. Uninstalling removes application data.

## Details worth knowing

Whole-book page counts are approximate; chapter pages follow the current layout. Interface strings are supplied for 21 languages, with editorial review still pending. Cloud synchronization and Memory Loop integration are planned.

Books and reading data stay on the device. Translation is optional and requires your own OpenAI key and an internet connection. EPUB is the supported format in this release; PDF and additional formats are not available yet. Development continues, and broader device and accessibility testing remains in progress.

## Part of REImproved

Part of REImproved, an ecosystem of focused apps connected through one REI account, shared settings and integrations. We rethink familiar tools, remove clutter and refine the everyday features that matter.

## License

Public licensing for the original Readamour code has not been selected. All rights are reserved while that decision is pending. Third-party components retain their own licenses; bundled notices are in [app/src/main/assets/licenses](app/src/main/assets/licenses).
