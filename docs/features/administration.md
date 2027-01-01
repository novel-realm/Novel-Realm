# Administration

The admin space of the web site shows an administrator how the community reads and lets them moderate it. It answers at `/admin` to the members whose email `ADMIN_EMAILS` lists, as [Security and privacy](../architecture/security.md#administrators) explains, in French or in English: the language is the one of the browser until the button of the header sets another. The app has no part of it. This guide says what each page counts and where the numbers come from, then follows a report from its arrival to the mail its author receives. The module `insight` of the API answers the pages of figures and writes nothing; the module `moderation` holds the cases, the decisions and their log.

## The pages

One header stays over every page. It holds the button that reduces the rail to its icons, the search over members, novels and pages, the language, the theme and the account. `Ctrl B` reduces the rail and `Ctrl K` opens the search, and the browser keeps the state of the rail. On a screen of at most 900 pixels, the same button opens the rail over the page.

The rail lists nine pages in four groups. The following table gives what each one answers and the endpoint it reads under `/api/admin`:

| Page | What it answers | Endpoint |
|---|---|---|
| Overview | How reading goes over the period, what waits for an administrator, how far the new members got | `insight/overview` |
| Novels | Which novels are read, by how many members, for how long, and which gain or lose readers | `insight/novels`, `insight/novels/{id}`, `insight/chapters` |
| Sources | What each source of the index, and each source of a repository under its fixed name, brings: readers, time, novels in the libraries and in the catalogue | `insight/sources` |
| Members | Who reads, who stopped, who never opened a chapter, and the page of one member | `insight/members`, `insight/members/{id}` |
| Retention | The share of members still there after some days, by week of joining, first novel, first source and language | `insight/retention` |
| Discussions | What members write, where and who | `insight/discussions`, `insight/messages` |
| Moderation | The reports that wait, the decision on each and the log of the team | `moderation/cases`, `moderation/actions` |
| Duplicates | The works of the catalogue that carry the same title, and their merge | `works/duplicates`, `works/merge` |
| Application | The versions of the app the phones run and their notifications | `insight/application` |

Two filters follow the administrator from page to page: a period of 7, 28 or 90 days that ends today, and a group. The group tells the team, the accounts marked **Us** on the page of a member, from the others, so that the figures of a small community are not those of the people who build it. Marking an account changes nothing else: it gives no right.

## How reading is counted

The phone sends the time spent on a chapter as an addition, and `member_chapter` only keeps its total. `member_reading_day` keeps the same time by novel and by day, which the sync adds in the transaction that adds the total: the day is the one the phone gives the reading, or today when it gives none or one in the future. Days are those of UTC. The table starts with the days the readings already stored could tell, each reading on the day it was last opened, so the figures before it are lower than what was read.

Every page counts from the same views of the database, declared in `db/migrations/2026-12-24_49_insight_views.sql`: `insight_reading` holds one row per member, novel and day with the time and the chapters finished, `insight_writing` what members publish, `insight_mark` their reactions and quotes, and `insight_presence` when each was last seen. A reader is a member with some reading that day. A deleted account counts nowhere. `MetricService` turns the views into the figures of a page, day by day, beside the same number of days before; a figure recorded for less long than that says since when instead of a comparison.

The figures of a member with a private profile count in every total. The titles they read, on the page of that member and in the list of the members, stay on the server, and the page says that they are hidden.

## Moderation

A case gathers the open reports of one target: a profile, a post, a reply, a comment under a chapter or on a passage, a review, a private message or a conversation. The page shows the oldest first, with the evidence kept at the time of the report, the messages around it, who reported it and how far each of them had read. [Reports and moderation](../architecture/security.md#reports-and-moderation) describes the reports themselves, which the same table still holds.

A decision settles every open report of the case. The following table gives the moves and the targets the API offers them for:

| Move | Targets | What it changes |
|---|---|---|
| Nothing to report | all | Nothing but the reports |
| Warn the member | all | Nothing but the reports, and the member is told |
| Mark as a spoiler | Chapter and passage comments, reviews | [The spoiler gate](reading.md#the-spoiler-gate) applies the decision until the team undoes it. The queue keeps the full evidence. |
| Hide until a chapter | posts about a novel, except those that share a quote | The post opens to readers from that chapter on |
| Hide the message | posts, replies, comments, reviews and private messages | The message leaves the threads, the lists and the bells. The author of a post still reads it, and a review keeps its rating. |
| Remove the picture and the bio | profiles | The avatar, the banner and the biography go |

A decision other than **Nothing to report** may add a suspension of 1, 7 or 30 days, or a final one. A suspended member still reads, keeps their library in sync and can report, but publishes nothing: no comment, review, post, message or follow, and no new pseudo, picture or biography. The API answers `403` with the code `ACCOUNT_SUSPENDED`, and the mail gives the reason and the end. They can still take back what they published. An administrator can also act without a report, from the page of a member: hide a message, suspend or lift, rename, or give a temporary password to an account that has one. No action applies to an administrator: a report about one is only settled.

The log, `moderation_action`, keeps who did what, to whom, when and why, with what it takes to undo it. Undoing puts the message, the profile or the pseudo back, lifts the suspension and opens the reports again. When a post was held back or a profile cleared twice, the newest action is undone first. The pictures and the biography of a cleared profile are forgotten after 30 days and the former pseudo of a renamed member after 7, undone or not, after which the action stays in the log without a way back; the log never shows a former pseudo, because some members typed their password there. The closing of an account erases from the log what it held of the member.

The author learns of a decision by mail two minutes later, unless it was undone in between, or the suspension it tells of lifted. The mail is in English, whatever the language of their account, and the administrator reads and rewrites the text before they decide, or empties it to send nothing. The log then shows each mail and when it left. `ModerationMailJob` sends the mails, once each, and tries again for a day when the mail server refuses. The reporters are not told.

## Duplicates

Two works are the same novel when their titles hold the same letters, whatever their case, spaces and punctuation, which `novel_title_key` computes. The page lists them with the readers, the comments and the reviews of each sheet, and merges them into the one that has the most to say. The merge is the one [Merge two works](../runbooks/merge-two-works.md) describes, and nothing undoes it. Two novels can bear the same title: the page says when the authors differ, and an administrator reads before merging.
