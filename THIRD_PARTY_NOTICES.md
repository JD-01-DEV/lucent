# Third-party notices

Lucent's own source is licensed under Apache-2.0 (see `LICENSE`). The debug
alpha additionally bundles the following open-source components for the opt-in
on-device wake word (“Hey Lucent”):

## sherpa-onnx Android runtime

- Component: `sherpa-onnx` v2.0.4 Android AAR (slimmed to arm64-v8a; packaged as
  `app/libs/sherpa-onnx-2.0.4-arm64-v8a.aar`).
- Project: https://github.com/k2-fsa/sherpa-onnx
- License: Apache License 2.0 (https://www.apache.org/licenses/LICENSE-2.0).
- Copyright: the sherpa-onnx authors and contributors.
- Bundled native libraries: `libsherpa-onnx-jni.so`,
  `libsherpa-onnx-c-api.so`, `libsherpa-onnx-cxx-api.so`, `libonnxruntime.so`.

## sherpa-onnx KWS model

- Model: `sherpa-onnx-kws-zipformer-zh-en-3M-2025-12-20` (int8 chunk-8 encoder
  and joiner, fp32 decoder, phoneme `tokens.txt`; copied to
  `app/src/main/assets/wake/`).
- Source: https://github.com/k2-fsa/sherpa-onnx/releases/tag/kws-models and the
  original ModelScope model by pkufool:
  https://modelscope.cn/models/pkufool/icefall-kws-zipformer-zh-en-3M-2025-12-20
- License: Apache License 2.0, as declared on the upstream ModelScope model
  repository. The official release archive does not include a separate LICENSE
  file; upstream maintainers confirmed Apache-2.0 in the ModelScope repository.
  Training-data provenance for this model is not separately documented upstream.

## ONNX Runtime

- Component: ONNX Runtime (bundled inside the sherpa-onnx AAR as
  `libonnxruntime.so`).
- Project: https://github.com/microsoft/onnxruntime
- License: MIT License.
- Copyright (c) Microsoft Corporation.

### MIT License text

Permission is hereby granted, free of charge, to any person obtaining a copy of
this software and associated documentation files (the "Software"), to deal in
the Software without restriction, including without limitation the rights to
use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of
the Software, and to permit persons to whom the Software is furnished to do so,
subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
