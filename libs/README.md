# Reference jars (not committed)

The build needs Sodium (and, optionally, the Distant Horizons API) on the compile classpath.
Those jars are **not** redistributed in this repository — fetch them yourself and drop them into
this `libs/` directory. `.gitignore` excludes `libs/*.jar`.

All jars come from [Modrinth](https://modrinth.com) (project ids: Sodium `AANobbMI`,
Distant Horizons `uCdwusMi`).

## Which branch needs what

### `neoforge-1.21.1` (Minecraft 1.21 – 1.21.1)

| File | Where it comes from |
| --- | --- |
| `sodium-neoforge-0.6.13+mc1.21.1.jar` | Sodium 0.6.13 for 1.21.1 (legacy build queue + old options screen) |
| `sodium-neoforge-0.8.13+mc1.21.1-code.jar` | **inner** jar of a Sodium 0.8.x build for 1.21.1 (see below) |
| `sodium-neoforge-api-0.8.14-beta.3+mc1.21.1.jar` | Sodium 0.8 config API artifact |
| `distanthorizons-api-3.3.3.jar` | extracted from the DH 3.3.3 jar, `api` + `coreapi` packages only |

### `neoforge-1.21.2-1.21.5`

| File | Where it comes from |
| --- | --- |
| `sodium-neoforge-0.6.13+mc1.21.5.jar` | Sodium 0.6.13 for 1.21.5 (this band ships the 0.6 line only) |
| `distanthorizons-api-3.4.1.jar` | extracted from DH 3.4.1 for 1.21.5 |

### `neoforge-1.21.6-1.21.10`

| File | Where it comes from |
| --- | --- |
| `sodium-neoforge-0.7.3+mc1.21.10.jar` | Sodium 0.7.3 for 1.21.10 (outer jar) |
| `sodium-neoforge-0.7.3+mc1.21.10-code.jar` | **inner** jar of that build — this is what the mixins compile against |
| `distanthorizons-api-3.4.1.jar` | extracted from DH 3.4.1 for 1.21.10 |

### `neoforge-1.21.11`

| File | Where it comes from |
| --- | --- |
| `sodium-neoforge-0.8.15+mc1.21.11-code.jar` | **inner** jar of Sodium 0.8.15 for 1.21.11 |
| `distanthorizons-api-3.4.1.jar` | extracted from DH 3.4.1 for 1.21.11 |

## Extracting the inner jar

Recent Sodium builds are wrappers that keep the implementation in a jar-in-jar payload. The
mixin code must compile against that payload, not against the wrapper:

```bash
unzip -p sodium-neoforge-0.8.15+mc1.21.11.jar 'META-INF/jarjar/*-mod.jar' \
  > sodium-neoforge-0.8.15+mc1.21.11-code.jar
```

## Extracting the Distant Horizons API

Only the `api` and `coreapi` packages are needed, and `coreapi` is required — the API types
reference `coreapi.interfaces.dependencyInjection.IBindable`:

```bash
unzip -o DistantHorizons-3.4.1-1.21.5-fabric-neoforge.jar \
  'com/seibel/distanthorizons/api/*' 'com/seibel/distanthorizons/coreapi/*' -d dh-api
cd dh-api && jar --create --file ../distanthorizons-api-3.4.1.jar .
```

## Why these versions

Sodium's generation does not follow Minecraft's version layout — see
[`../BANDS.md`](../BANDS.md). In short: 1.21.2–1.21.5 only has the 0.6 line, 1.21.6–1.21.10 has
0.7, 1.21.10 also has 0.7, and 1.21.11 only has 0.8. The compile-time jar has to match the
generation *and* the Minecraft version the band targets.
