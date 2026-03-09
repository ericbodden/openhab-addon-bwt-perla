# Build Notes

## Dependencies (explicit versions required - BOM import doesn't work standalone)

### Provided (in OH runtime)
| GroupId | ArtifactId | Version |
|---|---|---|
| `org.openhab.core.bundles` | `org.openhab.core` | 5.1.0 |
| `org.openhab.core.bundles` | `org.openhab.core.thing` | 5.1.0 |
| `org.openhab.core.bundles` | `org.openhab.core.io.net` | 5.1.0 |
| `com.google.code.gson` | `gson` | 2.11.0 |
| `org.osgi` | `org.osgi.service.component.annotations` | 1.5.1 |
| `org.osgi` | `osgi.core` | 8.0.0 |
| `org.eclipse.jdt` | `org.eclipse.jdt.annotation` | 2.2.800 |
| `org.slf4j` | `slf4j-api` | 2.0.16 |
| `javax.measure` | `unit-api` | 2.2 |
| `tech.units` | `indriya` | 2.2 |
| `si.uom` | `si-units` | 2.2 |
| `si.uom` | `si-quantity` | 2.2 |

### Test
| GroupId | ArtifactId | Version |
|---|---|---|
| `org.junit.jupiter` | `junit-jupiter-api` | 5.11.4 |
| `org.junit.jupiter` | `junit-jupiter-engine` | 5.11.4 |
| `org.mockito` | `mockito-core` | 5.14.2 |
| `org.mockito` | `mockito-junit-jupiter` | 5.14.2 |

## Build Plugins
- `bnd-maven-plugin` 7.1.0 - generates OSGi MANIFEST.MF
- `maven-jar-plugin` 3.4.2 - uses generated manifest
- `maven-compiler-plugin` 3.13.0 - Java 21
- `maven-surefire-plugin` 3.5.2 - with `--add-opens` for Mockito on Java 25

## Repositories
- `https://openhab.jfrog.io/artifactory/libs-release`
- `https://openhab.jfrog.io/artifactory/libs-snapshot`

## Gotchas
- `addon.xml` id must be plain binding ID (`bwtperla`), not prefixed (`binding-bwtperla`)
- UoM deps (`javax.measure`, `indriya`, `si.uom`) must be explicit - not pulled transitively
- `Units.LITRE_PER_HOUR` doesn't exist - construct: `Units.LITRE.divide(Units.HOUR)`
- `Units.MILLILITRE` doesn't exist - construct: `Units.LITRE.divide(1000)`
- `VolumetricFlowRate` is in `org.openhab.core.library.dimension`, not `javax.measure.quantity`
- `SIUnits.GRAM` exists (not in `Units`)
- Mockito 5.x on Java 25 can't mock concrete classes reliably - use test stubs extending the class
- `bnd.bnd` must not export internal packages (`-exportcontents: !...internal.*`)
