/**
 * Formulário de entrada da aplicação.
 * Coordena validação, login real e gravação da sessão global.
 */
import { Eye, EyeOff, LoaderCircle } from 'lucide-react';
import { FormEvent, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { login } from '../../services/auth';
import { ApiError } from '../../services/api';
import { establishSession } from '../../services/session';
import { dashboardPathByRole } from '../../types/auth';
import { Button } from '../ui/Button';
import { Input } from '../ui/Input';

interface FormErrors {
  email?: string;
  password?: string;
}

export function LoginForm() {
  const navigate = useNavigate();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<FormErrors>({});

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    // A validação acontece no cliente para dar resposta imediata, mas o
    // backend continua responsável por validar e autorizar o login.
    event.preventDefault(); 
    setError(null);

    const normalizedEmail = email.trim();
    const validationErrors: FormErrors = {};

    if (!normalizedEmail) {
      validationErrors.email = 'Informe seu e-mail.';
    } else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(normalizedEmail)) {
      validationErrors.email = 'Informe um e-mail válido.';
    }

    if (!password) {
      validationErrors.password = 'Informe sua senha.';
    }

    setFieldErrors(validationErrors);

    if (Object.keys(validationErrors).length > 0) {
      return;
    }

    setIsSubmitting(true);
    try {
      const payload = await login({
        email: normalizedEmail,
        password,
      });

      const user = establishSession(payload);
      navigate(dashboardPathByRole[user.role], { replace: true });
    } catch (caughtError) {
      setError(
        caughtError instanceof ApiError && caughtError.status === 401
          ? 'E-mail ou senha inválidos.'
          : caughtError instanceof ApiError
            ? caughtError.message
            : 'Não foi possível entrar. Tente novamente.',
      );
    } finally {
      setIsSubmitting(false);
    }
  }

  return (
    <div className="w-full max-w-md">
      <div className="mb-8">
        <p className="font-inter text-sm font-medium text-maestro-teal">Acesse sua conta</p>
        <h1 className="mt-2 font-poppins text-3xl font-semibold tracking-tight text-maestro-navy">
          Boas-vindas ao Maestro
        </h1>
        <p className="mt-3 font-inter text-sm leading-6 text-slate-600">
          Entre com suas credenciais corporativas para continuar.
        </p>
      </div>

      <form className="space-y-5" onSubmit={handleSubmit} noValidate>
        <Input
          label="E-mail corporativo"
          name="email"
          type="email"
          autoComplete="email"
          placeholder="nome@empresa.com"
          value={email}
          onChange={(event) => {
            setEmail(event.target.value);
            setFieldErrors((currentErrors) => ({ ...currentErrors, email: undefined }));
          }}
          error={fieldErrors.email}
          required
          disabled={isSubmitting}
        />
        <Input
          label="Senha"
          name="password"
          type={showPassword ? 'text' : 'password'}
          autoComplete="current-password"
          placeholder="Digite sua senha"
          value={password}
          onChange={(event) => {
            setPassword(event.target.value);
            setFieldErrors((currentErrors) => ({ ...currentErrors, password: undefined }));
          }}
          error={fieldErrors.password}
          required
          disabled={isSubmitting}
          endAdornment={
            <button
              type="button"
              className="rounded p-1 text-slate-500 transition hover:text-maestro-teal focus:outline-none focus:ring-2 focus:ring-maestro-tealLight"
              onClick={() => setShowPassword((currentValue) => !currentValue)}
              aria-label={showPassword ? 'Ocultar senha' : 'Mostrar senha'}
              aria-pressed={showPassword}
            >
              {showPassword ? <EyeOff size={19} aria-hidden="true" /> : <Eye size={19} aria-hidden="true" />}
            </button>
          }
        />

        {error && (
          <p className="rounded-lg border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-700" role="alert">
            {error}
          </p>
        )}

        <Button type="submit" disabled={isSubmitting}>
          {isSubmitting ? <LoaderCircle className="animate-spin" size={18} aria-label="Entrando" /> : 'Entrar'}
        </Button>
      </form>
    </div>
  );
}
