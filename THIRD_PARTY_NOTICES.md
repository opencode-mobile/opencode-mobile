# Third-party notices

OpenCode Mobile includes or builds with the third-party components below. Each
keeps its own license; the GPL in [LICENSE](LICENSE) does not change it.

## xterm.js and @xterm/addon-fit

Vendored in `shared/terminal-web/` (`xterm.js`, `xterm.css`, `addon-fit.js`).
<https://github.com/xtermjs/xterm.js>

```text
Copyright (c) 2017-2019, The xterm.js authors (https://github.com/xtermjs/xterm.js)
Copyright (c) 2014-2016, SourceLair Private Company (https://www.sourcelair.com)
Copyright (c) 2012-2013, Christopher Jeffrey (https://github.com/chjj/)

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in
all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
THE SOFTWARE.
```

## Lucide icons

Generated into the Android and iOS icon sets from
[lucide-static](https://lucide.dev) 1.43.0. ISC License, Copyright (c) Lucide
Contributors. Portions are derived from Feather, MIT License, Copyright (c)
2013-2023 Cole Bemis.

```text
Permission to use, copy, modify, and/or distribute this software for any
purpose with or without fee is hereby granted, provided that the above
copyright notice and this permission notice appear in all copies.

THE SOFTWARE IS PROVIDED "AS IS" AND THE AUTHOR DISCLAIMS ALL WARRANTIES
WITH REGARD TO THIS SOFTWARE INCLUDING ALL IMPLIED WARRANTIES OF
MERCHANTABILITY AND FITNESS. IN NO EVENT SHALL THE AUTHOR BE LIABLE FOR
ANY SPECIAL, DIRECT, INDIRECT, OR CONSEQUENTIAL DAMAGES OR ANY DAMAGES
WHATSOEVER RESULTING FROM LOSS OF USE, DATA OR PROFITS, WHETHER IN AN
ACTION OF CONTRACT, NEGLIGENCE OR OTHER TORTIOUS ACTION, ARISING OUT OF
OR IN CONNECTION WITH THE USE OR PERFORMANCE OF THIS SOFTWARE.
```

## Desktop terminology from opencode

`l10n/desktop-terms.json` holds the OpenCode desktop app's translations of shared
terms (session, agent, model, …), read from the i18n files of
[opencode](https://github.com/anomalyco/opencode) (MIT License, Copyright (c)
2025 opencode) by `scripts/l10n/import-desktop-terms.mjs`. The MIT License text
is below, under the file-type icons.

## File-type icons from opencode and the Material Icon Theme

Vendored in `icons/file-types/` and generated into the Android and iOS
file-type icon sets. The SVGs and the file-name lookup tables come from
[opencode](https://github.com/anomalyco/opencode) (MIT License, Copyright (c)
2025 opencode); the artwork is from the
[Material Icon Theme](https://github.com/material-extensions/vscode-material-icon-theme)
(MIT License, Copyright (c) Philipp Kief).

```text
Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in
all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
THE SOFTWARE.
```

## Code color presets from editor themes

The code color values in `shared/syntax-presets/` (Nocturne, Citrus, Paper, and
Neon dark) are derived from these editor themes by
`scripts/generate-syntax-presets.mjs`, reading the theme files packaged in
[@shikijs/themes](https://github.com/shikijs/textmate-grammars-themes)
(MIT, Copyright (c) 2021 Pine Wu, Copyright (c) 2023 Anthony Fu).

| Preset | Theme | Source | Copyright |
| --- | --- | --- | --- |
| Nocturne dark | One Dark Pro | <https://github.com/Binaryify/OneDark-Pro> | Copyright (c) 2013-2022 Binaryify |
| Nocturne light | One Light | <https://github.com/akamud/vscode-theme-onelight> | Copyright (c) 2015 Mahmoud Ali |
| Citrus | Solarized Dark and Light | <https://github.com/microsoft/vscode>, palette from <https://github.com/altercation/solarized> | Copyright (c) 2015 - present Microsoft Corporation; palette Copyright (c) 2011 Ethan Schoonover |
| Paper | GitHub Dark Default and Light Default | <https://github.com/primer/github-vscode-theme> | Copyright (c) 2020 Primer |
| Neon dark | Dracula | <https://github.com/dracula/visual-studio-code> | Copyright (c) 2016 Dracula Theme |

Each is distributed under the MIT License:

```text
Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in
all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## The voice engine

OpenCode Mobile and Hex Code both link the on-device voice engine in
`shared/voice-engine/`, so everything in this section ships in both apps.

- `shared/voice-engine/adapter/ios/ParakeetTranscriber.swift` and
  `TakeRecorder.swift` are adapted from `ParakeetTranscriber.swift` and
  `AudioBackend.swift` in [Hex](https://github.com/anomalyco/hex):

  ```text
  MIT License

  Copyright (c) 2026 Christopher Langton

  Permission is hereby granted, free of charge, to any person obtaining a copy
  of this software and associated documentation files (the "Software"), to deal
  in the Software without restriction, including without limitation the rights
  to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
  copies of the Software, and to permit persons to whom the Software is
  furnished to do so, subject to the following conditions:

  The above copyright notice and this permission notice shall be included in all
  copies or substantial portions of the Software.

  THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
  IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
  FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
  AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
  LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
  OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
  SOFTWARE.
  ```

- Parts of `shared/voice-engine/adapter/android/` (the native bridge, its build
  and Hex's model download code) are copied from Hex's Android app under the
  same MIT License above; `shared/voice-engine/adapter/android/HEX_NOTICE.md`
  lists the files, the commit and the changes.
- [transcribe.cpp](https://github.com/anomalyco/transcribe.cpp) (MIT License,
  Copyright (c) 2026 The transcribe.cpp authors), with the ggml, Silero VAD and
  miniz code it vendors (each MIT License), is downloaded at build time at a
  pinned commit, checked against a pinned checksum, and linked into
  `libvoiceengine.so` and `libvoiceengine_dotprod.so`.
- On Android, the native libraries statically link two LLVM runtimes from the
  Android NDK (r27c, LLVM 18): the OpenMP runtime (`libomp`, through
  `-static-openmp`) and libc++ (`c++_static`). Both are under the
  [Apache License 2.0 with LLVM Exceptions](https://llvm.org/LICENSE.txt)
  (`Apache-2.0 WITH LLVM-exception`); the OpenMP runtime's
  [LICENSE.TXT](https://github.com/llvm/llvm-project/blob/llvmorg-18.1.8/openmp/LICENSE.TXT)
  also carries its legacy University of Illinois/NCSA and MIT terms and Intel's
  software grant. The LLVM Exceptions waive the attribution conditions for
  runtime code compiled into a program; it is listed here anyway.
- On iOS, the engine runs speech recognition through
  [FluidAudio](https://github.com/FluidInference/FluidAudio) 0.18.5 by
  FluidInference, under the Apache License 2.0 (text below). The engine builds
  it without its optional traits (text-to-speech, speaker diarization and NeMo
  text normalization, see `shared/voice-engine/Package.swift`), which leaves out
  the components its `ThirdPartyLicenses/` folder lists for those features.
  FluidAudio always compiles its copy of fastcluster:

  ```text
  Copyright:
    * Until package version 1.1.23: (c) 2011 Daniel Müllner <https://danifold.net>
    * All changes from version 1.1.24 on: (c) Google Inc. <https://www.google.com>
  All rights reserved.

  Redistribution and use in source and binary forms, with or without
  modification, are permitted provided that the following conditions are met:

    * Redistributions of source code must retain the above copyright notice,
      this list of conditions and the following disclaimer.
    * Redistributions in binary form must reproduce the above copyright notice,
      this list of conditions and the following disclaimer in the documentation
      and/or other materials provided with the distribution.

  THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
  AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
  IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
  DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE
  FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
  DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
  SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER
  CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
  OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
  OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
  ```

### Speech models

The apps bundle no speech model. They download one from Hugging Face only when
the person picks it, from the conversion publisher's repository at a pinned
revision: GGUF files by
[handy-computer](https://huggingface.co/handy-computer) on Android, Core ML
bundles by [FluidInference](https://huggingface.co/FluidInference) on iOS. Each
model keeps the license of its original, which the conversion repositories
state on their model cards.

| Model | Original | Downloaded from | License |
| --- | --- | --- | --- |
| Parakeet TDT-CTC 110M | [NVIDIA](https://huggingface.co/nvidia/parakeet-tdt_ctc-110m) | [Android](https://huggingface.co/handy-computer/parakeet-tdt_ctc-110m-gguf) | [CC-BY-4.0](https://creativecommons.org/licenses/by/4.0/) |
| Parakeet TDT 0.6B v2 | [NVIDIA](https://huggingface.co/nvidia/parakeet-tdt-0.6b-v2) | [Android](https://huggingface.co/handy-computer/parakeet-tdt-0.6b-v2-gguf), [iOS](https://huggingface.co/FluidInference/parakeet-tdt-0.6b-v2-coreml) | [CC-BY-4.0](https://creativecommons.org/licenses/by/4.0/) |
| Parakeet Ultra | [moondream](https://huggingface.co/moondream/parakeet-ultra) | [Android](https://huggingface.co/handy-computer/parakeet-ultra-gguf), [iOS](https://huggingface.co/FluidInference/parakeet-ultra-coreml) | [CC-BY-4.0](https://creativecommons.org/licenses/by/4.0/) |
| Parakeet Redux | [moondream](https://huggingface.co/moondream/parakeet-redux) | [iOS](https://huggingface.co/FluidInference/parakeet-redux-coreml) | [CC-BY-4.0](https://creativecommons.org/licenses/by/4.0/) |
| Whisper small | [OpenAI](https://huggingface.co/openai/whisper-small) | [Android](https://huggingface.co/handy-computer/whisper-small-gguf) | Apache-2.0 (text below) |
| Whisper large-v3-turbo | [OpenAI](https://huggingface.co/openai/whisper-large-v3-turbo) | [Android](https://huggingface.co/handy-computer/whisper-large-v3-turbo-gguf) | MIT (text above) |
| Whisper base (Hex Code only) | [OpenAI](https://huggingface.co/openai/whisper-base) | [Android](https://huggingface.co/handy-computer/whisper-base-gguf) | Apache-2.0 (text below) |
| Silero VAD (pause detection) | [Silero Team](https://github.com/snakers4/silero-vad) | [Android](https://huggingface.co/handy-computer/silero-vad-v6.2-gguf), [iOS](https://huggingface.co/FluidInference/silero-vad-coreml) | MIT (text above), Copyright (c) 2020-present Silero Team |

The Whisper licenses are those OpenAI's model cards on Hugging Face state;
OpenAI's [whisper](https://github.com/openai/whisper) repository releases its
code and model weights under the MIT License, Copyright (c) 2022 OpenAI. The
publishers converted the models (the GGUF files, except Silero VAD's, are
quantized to 8 bits); the apps do not change them.

Models found through the apps' Hugging Face search come from third parties
under their own licenses, shown on each model's Hugging Face page. OpenCode
Mobile and Hex Code neither publish nor review them.

### Apache License 2.0

The text that applies to FluidAudio, the Whisper models marked Apache-2.0 and,
with the LLVM Exceptions, the LLVM runtimes above:

<details>
<summary>Apache License, Version 2.0</summary>

```text
                                 Apache License
                           Version 2.0, January 2004
                        http://www.apache.org/licenses/

   TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION

   1. Definitions.

      "License" shall mean the terms and conditions for use, reproduction,
      and distribution as defined by Sections 1 through 9 of this document.

      "Licensor" shall mean the copyright owner or entity authorized by
      the copyright owner that is granting the License.

      "Legal Entity" shall mean the union of the acting entity and all
      other entities that control, are controlled by, or are under common
      control with that entity. For the purposes of this definition,
      "control" means (i) the power, direct or indirect, to cause the
      direction or management of such entity, whether by contract or
      otherwise, or (ii) ownership of fifty percent (50%) or more of the
      outstanding shares, or (iii) beneficial ownership of such entity.

      "You" (or "Your") shall mean an individual or Legal Entity
      exercising permissions granted by this License.

      "Source" form shall mean the preferred form for making modifications,
      including but not limited to software source code, documentation
      source, and configuration files.

      "Object" form shall mean any form resulting from mechanical
      transformation or translation of a Source form, including but
      not limited to compiled object code, generated documentation,
      and conversions to other media types.

      "Work" shall mean the work of authorship, whether in Source or
      Object form, made available under the License, as indicated by a
      copyright notice that is included in or attached to the work
      (an example is provided in the Appendix below).

      "Derivative Works" shall mean any work, whether in Source or Object
      form, that is based on (or derived from) the Work and for which the
      editorial revisions, annotations, elaborations, or other modifications
      represent, as a whole, an original work of authorship. For the purposes
      of this License, Derivative Works shall not include works that remain
      separable from, or merely link (or bind by name) to the interfaces of,
      the Work and Derivative Works thereof.

      "Contribution" shall mean any work of authorship, including
      the original version of the Work and any modifications or additions
      to that Work or Derivative Works thereof, that is intentionally
      submitted to Licensor for inclusion in the Work by the copyright owner
      or by an individual or Legal Entity authorized to submit on behalf of
      the copyright owner. For the purposes of this definition, "submitted"
      means any form of electronic, verbal, or written communication sent
      to the Licensor or its representatives, including but not limited to
      communication on electronic mailing lists, source code control systems,
      and issue tracking systems that are managed by, or on behalf of, the
      Licensor for the purpose of discussing and improving the Work, but
      excluding communication that is conspicuously marked or otherwise
      designated in writing by the copyright owner as "Not a Contribution."

      "Contributor" shall mean Licensor and any individual or Legal Entity
      on behalf of whom a Contribution has been received by Licensor and
      subsequently incorporated within the Work.

   2. Grant of Copyright License. Subject to the terms and conditions of
      this License, each Contributor hereby grants to You a perpetual,
      worldwide, non-exclusive, no-charge, royalty-free, irrevocable
      copyright license to reproduce, prepare Derivative Works of,
      publicly display, publicly perform, sublicense, and distribute the
      Work and such Derivative Works in Source or Object form.

   3. Grant of Patent License. Subject to the terms and conditions of
      this License, each Contributor hereby grants to You a perpetual,
      worldwide, non-exclusive, no-charge, royalty-free, irrevocable
      (except as stated in this section) patent license to make, have made,
      use, offer to sell, sell, import, and otherwise transfer the Work,
      where such license applies only to those patent claims licensable
      by such Contributor that are necessarily infringed by their
      Contribution(s) alone or by combination of their Contribution(s)
      with the Work to which such Contribution(s) was submitted. If You
      institute patent litigation against any entity (including a
      cross-claim or counterclaim in a lawsuit) alleging that the Work
      or a Contribution incorporated within the Work constitutes direct
      or contributory patent infringement, then any patent licenses
      granted to You under this License for that Work shall terminate
      as of the date such litigation is filed.

   4. Redistribution. You may reproduce and distribute copies of the
      Work or Derivative Works thereof in any medium, with or without
      modifications, and in Source or Object form, provided that You
      meet the following conditions:

      (a) You must give any other recipients of the Work or
          Derivative Works a copy of this License; and

      (b) You must cause any modified files to carry prominent notices
          stating that You changed the files; and

      (c) You must retain, in the Source form of any Derivative Works
          that You distribute, all copyright, patent, trademark, and
          attribution notices from the Source form of the Work,
          excluding those notices that do not pertain to any part of
          the Derivative Works; and

      (d) If the Work includes a "NOTICE" text file as part of its
          distribution, then any Derivative Works that You distribute must
          include a readable copy of the attribution notices contained
          within such NOTICE file, excluding those notices that do not
          pertain to any part of the Derivative Works, in at least one
          of the following places: within a NOTICE text file distributed
          as part of the Derivative Works; within the Source form or
          documentation, if provided along with the Derivative Works; or,
          within a display generated by the Derivative Works, if and
          wherever such third-party notices normally appear. The contents
          of the NOTICE file are for informational purposes only and
          do not modify the License. You may add Your own attribution
          notices within Derivative Works that You distribute, alongside
          or as an addendum to the NOTICE text from the Work, provided
          that such additional attribution notices cannot be construed
          as modifying the License.

      You may add Your own copyright statement to Your modifications and
      may provide additional or different license terms and conditions
      for use, reproduction, or distribution of Your modifications, or
      for any such Derivative Works as a whole, provided Your use,
      reproduction, and distribution of the Work otherwise complies with
      the conditions stated in this License.

   5. Submission of Contributions. Unless You explicitly state otherwise,
      any Contribution intentionally submitted for inclusion in the Work
      by You to the Licensor shall be under the terms and conditions of
      this License, without any additional terms or conditions.
      Notwithstanding the above, nothing herein shall supersede or modify
      the terms of any separate license agreement you may have executed
      with Licensor regarding such Contributions.

   6. Trademarks. This License does not grant permission to use the trade
      names, trademarks, service marks, or product names of the Licensor,
      except as required for reasonable and customary use in describing the
      origin of the Work and reproducing the content of the NOTICE file.

   7. Disclaimer of Warranty. Unless required by applicable law or
      agreed to in writing, Licensor provides the Work (and each
      Contributor provides its Contributions) on an "AS IS" BASIS,
      WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or
      implied, including, without limitation, any warranties or conditions
      of TITLE, NON-INFRINGEMENT, MERCHANTABILITY, or FITNESS FOR A
      PARTICULAR PURPOSE. You are solely responsible for determining the
      appropriateness of using or redistributing the Work and assume any
      risks associated with Your exercise of permissions under this License.

   8. Limitation of Liability. In no event and under no legal theory,
      whether in tort (including negligence), contract, or otherwise,
      unless required by applicable law (such as deliberate and grossly
      negligent acts) or agreed to in writing, shall any Contributor be
      liable to You for damages, including any direct, indirect, special,
      incidental, or consequential damages of any character arising as a
      result of this License or out of the use or inability to use the
      Work (including but not limited to damages for loss of goodwill,
      work stoppage, computer failure or malfunction, or any and all
      other commercial damages or losses), even if such Contributor
      has been advised of the possibility of such damages.

   9. Accepting Warranty or Additional Liability. While redistributing
      the Work or Derivative Works thereof, You may choose to offer,
      and charge a fee for, acceptance of support, warranty, indemnity,
      or other liability obligations and/or rights consistent with this
      License. However, in accepting such obligations, You may act only
      on Your own behalf and on Your sole responsibility, not on behalf
      of any other Contributor, and only if You agree to indemnify,
      defend, and hold each Contributor harmless for any liability
      incurred by, or claims asserted against, such Contributor by reason
      of your accepting any such warranty or additional liability.

   END OF TERMS AND CONDITIONS
```

</details>

## Libraries resolved by Gradle and Swift Package Manager

Android and iOS dependencies, including the Firebase SDKs, are fetched at
build time under their own licenses and are not stored in this repository.
The additional permission in [NOTICE](NOTICE) covers linking with Firebase and
Google Play services.
