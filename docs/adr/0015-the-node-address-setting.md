# ADR 0015: The Node Address Setting

- Status: accepted
- Date: 2026-12-21
- Owner: operator
- Class: situational. Supersede this record when musicindex ADR 0157 is superseded.
- Bar: crosses modules. The index base goes to the Library, the stations, the Live tab, Search, the pages and the
  boosts. An agent can also add a fixed index host by mistake.
- Uses: musicindex ADR 0157 R-NODE-1 to R-NODE-7 (the node address, the service list and the change flow), musicindex
  ADR 0117 R-CORE-1 (the lib owns the check), and ADR 0010 R-DOWNLOAD-6 of this app (clear text).
- Same rule as: Rainbrook (iPhone) ADR 0056. The two apps have the same labels, the same sequence and the same apply time.
- Task: [node-001](../tasks/node-task-001.md)

## Context

musicindex ADR 0157 gives one node address in the main settings of each phone app. Each app ADR gives the guard of
Check 3 and the platform permission for an `http` node on a local network.

Before this record, the app had the constant `NODE_BASE_URL` and two literal index hosts.

## Decision

### R-NODEAPP-1: One holder of the bases

1. `NodeCenter` is the one holder of the current `Services` of the process. Each user of the index base reads it
   from `NodeCenter`. No other file holds a base.
2. At start, `NodeCenter` uses the last good bases immediately. With no saved bases, it uses `nodeServices` of the lib
   with the result `NotFound` and the saved overrides.
3. The app accepts the field `lyrics` of the service list, but it does not keep or use that base. It ignores a lyrics
   value that an earlier build stored (musicindex ADR 0157 R-NODE-4 items 1 and 5).

### R-NODEAPP-2: Apply immediately

1. A good change applies the new bases with no restart. The Library model, the station list and the Live tab list
   get the new index base. The follows, the Library contents, the stations and the downloads stay.
2. A page or a list that opens after the change uses the new base.

### R-NODEAPP-3: The guard

1. `scripts/check.sh` searches `app/src/main` for `api.musicindex.org`, `musicindex.org/art`, `musicindex.org/v1`,
   `musicindex.org/podcast` and the string `"https://musicindex.org"`. A match stops the gate.
2. The links to the website pages, such as `musicindex.org/rainbrook/privacy`, are not service hosts and stay.
3. The default node comes only from `defaultNode()` of the lib.

### R-NODEAPP-4: Clear text

1. The manifest permits clear text for each host (ADR 0010 R-DOWNLOAD-6), so an `http` node on a private
   address needs no other permission.
2. The app has no network security configuration for the node. An Android network security configuration names
   domains and cannot name an IP range. The lib check of R-NODE-1 item 4 is the limit for `http`.

## Consequences

- When ADR 0010 R-DOWNLOAD-6 is superseded and clear text stops, an `http` node also stops. That change must then
  add a different permission for the private node.
- The guard does not find a host that is made from parts. The last review of a diff does that check.
