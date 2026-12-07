# cosmos-overworld (dev only)

Manual-acceptance datapack that replaces the vanilla overworld with the
`isekai_verify:cosmos` acceptance world (`minecraft:overworld` noise settings +
the `minecraft:normal` world preset).

This pack deliberately lives OUTSIDE every cell's `src/main/resources`: as long
as it sat on the dev classpath it leaked into `runServer`/`runGameTestServer`
(and broke the placed-feature GameTest's positive control, which reads the
normal preset). Copy it into a run world's `datapacks/` folder and create a new
world to take the cosmos acceptance shots:

    cp -R dev-datapacks/cosmos-overworld <run-dir>/world/datapacks/cosmos-overworld

Never ship it: it would clobber every consumer's overworld.
