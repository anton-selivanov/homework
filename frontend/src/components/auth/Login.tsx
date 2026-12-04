import { useState } from 'react';
import styles from './Login.module.css';
import { useActionError } from '../../hooks/core/useActionError';
import InlineBanner from '../ui/InlineBanner';
import TextField from '../ui/TextField';
import Button from '../ui/Button';

interface LoginProps {
  onLogin: (username: string, password: string) => Promise<void>;
}

export default function Login({ onLogin }: LoginProps) {
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const action = useActionError('Login failed');

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    action.run(async () => {
      await onLogin(username, password);
    });
  };

  return (
    <div className={styles.container}>
      <div className={styles.card}>
        <h1 className={styles.heading}>Homework</h1>
        <p className={styles.subtitle}>Log in to continue</p>
        {action.error && (
          <InlineBanner tone="error" message={action.error} onDismiss={action.clear} />
        )}
        <form className={styles.form} onSubmit={handleSubmit}>
          {/* The shared field shell (TextField) + canonical button (Button) —
              the same primitives as every other form, so the login's look
              can't drift from the app's controls. */}
          <div>
            <TextField
              id="username"
              label="Username"
              value={username}
              onChange={setUsername}
              autoComplete="username"
            />
          </div>
          <div>
            <TextField
              id="password"
              label="Password"
              type="password"
              value={password}
              onChange={setPassword}
              autoComplete="current-password"
            />
          </div>
          <Button type="submit" className={styles.submit} disabled={!username || !password}>
            Log In
          </Button>
        </form>
        <p className={styles.about}>
          A little home for what the family is studying. Read and browse freely — creating anything
          is completely optional.
        </p>
      </div>
    </div>
  );
}
