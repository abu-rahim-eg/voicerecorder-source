# Dereverb room distribution review, 2026-11-24

## Finding

The pinned audiojs ONNX weights are offered under GPL-3.0, with upstream checkpoint/config and architecture attribution documented. This is a free-source route, not a paid SDK. It is not a blanket distribution clearance for the app or training data. Keep redistribution review open. No APK was built and the model remains unbundled.

## Verified evidence

The pinned model card at revision b4c2d14da9f2199099656195b06fd8253fd16e1d identifies dereverb-room.fp16.onnx as60,241,089 bytes with SHA25699797e086a71d1cb57d50f3b5be93dcb7c89c49d1537c60487a488a24aaee9ee. It states GPL-3.0 for the converted weights. The same pinned repository includes full GPLv3 text.

The card identifies upstream anvuew/dereverb_room revision0b85f5b80b7f779b2dfe80f33a1b35b38af9376d, checkpoint dereverb_room_anvuew_sdr_13.7432.ckpt with SHA2562edec521f09e26341c1923dc82c8c52dbc86478b42b9999f679535743c970cb3 and a YAML config. The upstream pinned card itself labels GPL-3.0. Architecture code is separately attributed to ZFTurbo/Phil Wang, with ZFTurbo revision84b1eac0887756b4f1a9d7a1ff49105939749ed2 and an MIT license verified at that revision. MIT architecture licensing does not replace the weights' GPL terms.

The conversion card names the exporter script and command in audiojs/neural, but does not pin an exporter repository revision on the card. Its current README separates code/weights/training-data terms and says the room training voices are not named. Public cards do not establish a complete training-data rights chain.

## What is supported, and what is not cleared

- Supported by publisher evidence: identified pinned artifact, stated GPL-3.0 terms, architecture MIT provenance, original checkpoint pointer/hash, export script route and author attribution.
- Supported by license text: running unmodified work and private non-conveyed modifications are distinguished from conveying copies. Object-code conveyance has corresponding-source conditions; notices alone are not the whole obligation. App output is not automatically GPL solely because the model ran, but copyright questions depend on the output's actual content.
- Not cleared: whether a distributed app/model combination is one covered combined work, which exact materials constitute corresponding source for converted weights, exporter/build reproducibility at an exact revision, all training-data rights, or all other bundled library redistribution requirements. Runtime download instead of bundling is not automatically an exemption from applicable conditions.

## Before redistribution

Prepare a distribution-specific record: exact app/model versions and hashes, full notices/licenses, exact original checkpoint/config and exporter revision/scripts/dependencies, documented conversion changes and a reproducible source route. Review GPL corresponding-source delivery and app-license compatibility for the actual packaging/linkage/distribution method. Review any installation-information requirements if applicable. Keep attribution and warranty terms. Do not call the build cleared merely because licenses are visible in UI. A qualified licensing review is appropriate before external distribution if uncertainty remains.

No decision to relicense or publish the user's app is made here. No upstream source package, model or app is uploaded or sent to another party by this review.

## Sources inspected

1. Pinned converted model card: https://huggingface.co/audiojs/dereverb-room/blob/b4c2d14da9f2199099656195b06fd8253fd16e1d/README.md
2. Pinned full GPLv3 license: https://huggingface.co/audiojs/dereverb-room/blob/b4c2d14da9f2199099656195b06fd8253fd16e1d/LICENSE
3. Pinned upstream card: https://huggingface.co/anvuew/dereverb_room/blob/0b85f5b80b7f779b2dfe80f33a1b35b38af9376d/README.md
4. Pinned architecture license: https://github.com/ZFTurbo/Music-Source-Separation-Training/blob/84b1eac0887756b4f1a9d7a1ff49105939749ed2/LICENSE
5. Current exporter/package provenance README: https://github.com/audiojs/neural
6. Current converted card cross-check: https://huggingface.co/audiojs/dereverb-room

Direct GNU license/FAQ fetches failed in this pass, so the full pinned repository license was used rather than claiming those pages were inspected. Source types are primary model cards, source repository licenses and package documentation; independent legal opinions were not substituted for the actual terms. This report is technical provenance research, not legal advice or a legal clearance.
