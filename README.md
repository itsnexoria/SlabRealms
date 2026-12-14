# SlabRealms

Bounties, contracts and community goals for Paper 1.21+ (Java 21, Vault + an economy).

## Build
- Local: `mvn package`, jar appears in `target/`
- No install: push this folder to a GitHub repo, open Actions, download the `SlabRealms` artifact

## Commands
- `/bounty`, `/bounty add <player> [amount]`, `/bounty track <player>`, `/bounty top`
- `/contracts`, `/contract create [item amount reward]`, `/contract mine`, `/contract cancel <id>`, `/contract collect`
- `/goals`, `/goal donate <id> <amount>`, `/goal top`

## Placeholders
- `%slabrealms_bounty%`, `%slabrealms_contracts_open%`
- `%slabrealms_hunter_total%`, `hunter_period`, `donor_total`, `donor_period` (use these in ajLeaderboards)
- `%slabrealms_tophunter_name_1%`, `tophunter_value_1`, `tophunter_period_name_1` (1-10, same for `topdonor`)
- `%slabrealms_goal_iron_percent%`, `_progress`, `_target`

## Setup
- Delete any old `plugins/SlabRealms/config.yml` so new settings are created.
- If you use CommandWhitelist, allow the commands above.
- Check `/papi parse me %betterTeams_name%` shows your team; adjust `bounty.team-placeholder` if not.
- Restart after editing config.yml.

## 1.2
- Admin (`slabrealms.admin`): `/sr reload`, `/sr bounty remove <player>`, `/sr contract remove <id>`, `/sr goal reset <id>`, `/sr rotate`. Removals refund.
- Chat messages: `messages.yml`. GUI labels are not in it.
- New config: delete `config.yml` (not `data.yml`) and re-apply your changes.
- XP boosts need AuraSkills.

## 1.3
- `/daily`, `/bounty add <player> <amount> anon`, tab completion, "type exact amount" GUI buttons
- Goal types `MOB_KILL` (optional `entity`), `FISH`, `PLAYTIME`; reward `tiers`
- Missing config and message keys are added on startup. An existing `goals` section is not touched; copy the new goals from the jar's config.yml if wanted.
- Allow `/daily` in CommandWhitelist.

## 1.4
- `/contract create <item> <amount> <reward> <repeats>` (repeats paid upfront)
- `/contract kill <mob> <count> <reward>`, `/contract build <reward> <description>`, `/contract submit|abandon <id>`
- Build contracts: owner approves or rejects in `/contract mine`; unreviewed submissions pay out at expiry. Disputes: `/sr contract pay|remove <id>`
- `/contract daily`, `/contract rate <player> <1-5>`, `/contract rating <player>`, `/contract price <item>`

## 1.5
- GUI titles and lore: `gui-` keys in `messages.yml`
- Sort, filter and search buttons in bounty and contract menus
- Bedrock players get native forms (Floodgate)
- Goal rewards `sell-boost` (EconomyShopGUI sales only) and `drop-boost` (`drop-boost-items`)
- `/sr economy`
