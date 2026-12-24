import { useLocation, useNavigate } from 'react-router'
import { z } from 'zod'
import { SEGMENT_IDS, type Segment } from '../lib/segments.helpers'

const stateSchema = z.object({ segment: z.enum(SEGMENT_IDS) })

/**
 * The segment of the list, kept with the entry of the history: the way back from a member finds it again, and a link gives
 * its own with `state={{ segment: 'unread' }}`.
 */
export function useSegment(): [Segment, (segment: Segment) => void] {
  const location = useLocation()
  const navigate = useNavigate()

  const setSegment = (segment: Segment) => {
    void navigate(location.pathname, { state: { segment }, replace: true })
  }

  return [stateSchema.safeParse(location.state).data?.segment ?? 'all', setSegment]
}
