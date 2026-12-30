# Build Notes

## Dependencies

Everything comes from the BOMs of openHAB core, with the version in the property `ohc.version` of `pom.xml` (scope `provided`, for tests `org.openhab.core.bom.test`). The JAR contains no other libraries. `bnd-maven-plugin` generates the OSGi manifest.

## Gotchas
- `addon.xml` id must be plain binding ID (`bwtperla`), not prefixed (`binding-bwtperla`)
- `Units.LITRE_PER_HOUR` doesn't exist - construct: `Units.LITRE.divide(Units.HOUR)`
- `Units.MILLILITRE` doesn't exist - construct: `Units.LITRE.divide(1000)`
- `VolumetricFlowRate` is in `org.openhab.core.library.dimension`, not `javax.measure.quantity`
- `SIUnits.GRAM` exists (not in `Units`)
- Mockito 5.x on Java 25 can't mock concrete classes reliably - use test stubs extending the class
