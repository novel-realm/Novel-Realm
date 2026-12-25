import { readOptions } from '@/lib/api/api.query'

/** The novels the catalogue holds as several sheets. The sheet that keeps the others comes first. */
export const duplicatesQuery = readOptions('/api/admin/works/duplicates')
