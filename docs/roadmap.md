# Roadmap

What the mod does not do yet, and what each addition rests on. Order is
dependency order, not preference.

## Managed deposit

With this on, a shift-click lands in the region its item belongs to instead of
the first free slot, so a deposit no longer needs a sort afterwards.

The destination is chosen by the side that handles the click, so the deposit
takes one of two paths; `docs/managed-deposit.md` states both and the check each
one makes.

## Environment metadata

A version is published as `client_only_server_optional` once the server half
ships, and as `client_only` until then. Until the server half exists,
`client_only` is the truth: nothing in the mod runs on a server.

## Order

Managed deposit brings the server half with it, and the environment metadata
follows it.
