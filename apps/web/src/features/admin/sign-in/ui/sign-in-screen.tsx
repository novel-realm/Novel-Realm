import { useState } from 'react'
import { t } from '@lingui/core/macro'
import { useLocation, useNavigate } from 'react-router'
import { z } from 'zod'
import { FIELD_CLASSES, FormField } from '@/components/form-field/ui/form-field'
import { LogoIcon } from '@/components/logo/ui/logo'
import { Button } from '@/components/primitives/button'
import { paths } from '@/lib/routing/paths.constants'
import { useAdminSignIn } from '@/modules/session'

const stateSchema = z.object({ from: z.string().startsWith(paths.admin.overview) })

/** The sign-in of an administrator, who then lands on the page they asked for. */
export function SignInScreen() {
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const location = useLocation()
  const navigate = useNavigate()
  const signIn = useAdminSignIn()

  const submit = () => {
    signIn.mutate(
      { email, password },
      { onSuccess: () => void navigate(stateSchema.safeParse(location.state).data?.from ?? paths.admin.overview, { replace: true }) },
    )
  }

  return (
    <main className='grid min-h-dvh place-items-center px-5 pb-[12vh]'>
      <form
        className='w-full max-w-[320px]'
        onSubmit={(event) => {
          event.preventDefault()
          submit()
        }}
      >
        <LogoIcon className='size-9' />
        <h1 className='mt-4 text-xl font-semibold tracking-[-0.03em]'>{t`Administration`}</h1>
        <FormField label={t`Email`} className='mt-5'>
          <input
            type='email'
            autoComplete='username'
            required
            value={email}
            onChange={(event) => {
              setEmail(event.target.value)
            }}
            className={FIELD_CLASSES}
          />
        </FormField>
        <FormField label={t`Password`}>
          <input
            type='password'
            autoComplete='current-password'
            required
            value={password}
            onChange={(event) => {
              setPassword(event.target.value)
            }}
            className={FIELD_CLASSES}
          />
        </FormField>
        {signIn.error !== null && (
          <p role='alert' className='mt-3 text-destructive'>
            {signIn.error.message}
          </p>
        )}
        <Button type='submit' className='mt-5 w-full font-medium' disabled={signIn.isPending}>
          {t`Sign in`}
        </Button>
      </form>
    </main>
  )
}
