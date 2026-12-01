# CVA Labs Music Sequencer v1.0 (CVA MSeQ)

Created by CVA Labs.

The original CVA MSeQ source code and original assets are licensed under MIT;
see [LICENSE](LICENSE). Third-party software and sound assets retain their
separate licenses; see the bundled notices.

## Licensing and attribution

The app bundles GeneralUser GS v2.0.3, TinySoundFont, Google Oboe, Kotlin, and
AndroidX/Compose components. Their attributions and license texts are included
under `app/src/main/assets/licenses/` and are available in the app under
**PROJECT > About CVA MSeQ > LICENSES**. Oboe, Kotlin, and AndroidX/Compose are
licensed under Apache License 2.0.

GeneralUser GS permits use in software projects, but its author says the
origins of some included samples are uncertain. This caveat remains relevant
when redistributing the SoundFont, including in commercial software; review
the bundled license and seek legal advice for a definitive assessment.

CVA MSeQ is an independent application, not affiliated with or endorsed by
Yamaha. Yamaha and QY70 are trademarks of Yamaha Corporation. The app does not
include Yamaha firmware, ROM, or samples.

## Projects

The app starts with a blank project; it does not automatically reopen the
last project. Use **PROJECT** in the control panel for **New**, **Open**,
**Save**, **Save as**, **Close**, and **Export MIDI**. Save projects as JSON files and
open them using the Android file picker. Save updates the current file, or
opens the picker for a new project; Save as always creates a selected file.
If an opened file is read-only, use Save as. An asterisk indicates unsaved changes;
New, Open, Close, and Back ask before discarding them. Cancel and save first
if you want to keep those changes.

The old automatically saved project remains in private storage and can be
loaded using **Import previous project**. Save it as a file to keep editing it
in the new workflow. Legacy two-rhythm projects are converted on import; the
original private file is not modified.

MIDI export writes all six sections once in displayed order, including empty
sections, with section markers. It uses the project tempo; it
does not represent a recorded song arrangement.

## Step sequencer

Open **STEP** on the LCD. The first pair of arrows selects a track, the second
selects a bar, and **- / +** changes the eight displayed melodic MIDI pitches.
All seven tracks can be edited. The rhythm track shows BD, SD, closed/open
hi-hat, Tom1, Tom2, Ride and Crash, and uses eight matching pads in place of
the keyboard. The 16 columns represent sixteenth notes in the
selected bar; tap a cell to add or remove a note. The current playback step is
outlined in amber.

The grid shows note **starts**, not their duration. A cell also represents
unquantized notes starting within that sixteenth; tapping it removes all
onsets of that pitch in the cell. Existing notes retain their length and
velocity until removed. New notes have a length of one sixteenth and velocity
100. Melodic rows show the actual pitches used for playback and MIDI export.

Edits apply to the currently playing section immediately and cancel a queued
section change, like other pattern edits. They use project save and MIDI export.

Select **VOICE**, then **RHY**, to choose one of 12 GeneralUser GS drum kits.
Kits use the same eight GM drum notes but sound different.

Older projects are converted on load: the two rhythm tracks are merged, notes
outside the eight drum pitches are discarded, and the first rhythm track's kit
and mixer settings are retained, except SFX, which is replaced with Standard 1
because it lacks kick and snare. Imported files are not changed. The six
melodic tracks are unchanged.

## Recording

Press **REC** to start. The metronome is always audible while recording,
regardless of the separate **CLICK** playback setting. **PRE 2B** enables or
disables an eight-beat count-in; its highlight indicates that it is enabled. During the count-in the
playhead stays in place and keyboard notes are monitored but not recorded;
playback and recording begin after the count-in. Press REC again to end
recording, or STOP to end it and rewind. The pre-roll setting is remembered on
the device.

On the PLAY and MIXER pages, each track has **M** (mute) and **S** (solo).
Only one track can be soloed at a time; pressing its S again restores the
previous mute configuration. A muted track remains silent even if soloed.
Solo affects monitoring only: it is reset when changing project, is not saved,
and does not filter MIDI export. Live keyboard notes on inaudible tracks are
still recorded while recording is active, but are not monitored.

Chord controls and transposition have been removed. Older project files still
open: their saved chord fields are ignored and their stored notes play at their
original pitches. Opening does not modify the original file.

## Native recording test

On Windows with Visual Studio C++ tools installed, run the following from the
project directory. The test substitutes a fake output device but renders the
real engine and bundled SoundFont:

```bat
call "C:\Program Files\Microsoft Visual Studio\18\Community\VC\Auxiliary\Build\vcvars64.bat"
cl /EHsc /std:c++17 /Iapp\src\test\cpp /Iapp\src\main\cpp app\src\test\cpp\RecordingTest.cpp app\src\main\cpp\engine.cpp /Fe:RecordingTest.exe
RecordingTest.exe app\src\main\assets\GeneralUser-GS.sf2
```
