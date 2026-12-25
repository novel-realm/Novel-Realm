import { t } from '@lingui/core/macro'
import { useSetTeam } from '../hooks/member-decisions.mutations'

const TEAM = 'team'
const MEMBERS = 'members'

/** Whether a member counts with the team in the figures. The choice shows before the page has read it again. */
export function TeamSelect({ memberId, pseudo, isTeam }: Readonly<{ memberId: number; pseudo: string; isTeam: boolean }>) {
  const setTeam = useSetTeam({ id: memberId, pseudo })
  const shown = setTeam.isPending ? setTeam.variables : isTeam

  return (
    <select
      aria-label={t`Group`}
      value={shown ? TEAM : MEMBERS}
      disabled={setTeam.isPending}
      onChange={(event) => {
        setTeam.mutate(event.target.value === TEAM)
      }}
      className='-ml-1 h-5 cursor-pointer bg-background font-medium max-[680px]:h-10 max-[680px]:text-base'
    >
      <option value={MEMBERS}>{t`Member`}</option>
      <option value={TEAM}>{t`Us`}</option>
    </select>
  )
}
