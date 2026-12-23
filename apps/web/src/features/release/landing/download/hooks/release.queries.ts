import { readOptions } from '@/lib/api/api.query'

export const latestReleaseQuery = readOptions('/api/releases/latest')
