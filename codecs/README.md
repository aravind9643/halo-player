# Codecs

VX Player's FFmpeg decoders come from [NextLib](https://github.com/anilbeesetti/nextlib) 0.21.0 (GPL-3.0) with `nextlib.patch`:

- every decoder that FFmpeg itself has is built in
- the file reader takes RealMedia and other older containers, and skips unknown tracks instead of refusing the file
- formats without an Android name reach FFmpeg under the name of their decoder, with the parameters they need
- frames from files that only store decode times are shown in the right order, and files without an index can be searched

The *Codecs* workflow builds the library and plays the files that `samples.sh` makes and fetches on an emulator. Its `library` result is what lies in `app/libs`.
