import React, { useState } from 'react';
import { Lock, Mail, User } from 'lucide-react';
import { useApp } from '../services/AppContext';
import { GradientPrimaryButton, UzStarLogo } from '../components/UzBrandComponents';

export const AuthScreen: React.FC = () => {
  const { strings, signInLocal, registerLocal, setRoute, showToast } = useApp();
  const [mode, setMode] = useState<'signin' | 'register'>('signin');
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [loading, setLoading] = useState(false);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!email.trim() || !password.trim()) return;
    setLoading(true);
    try {
      if (mode === 'register') {
        const ok = await registerLocal(name || email.split('@')[0], email, password);
        if (!ok) showToast('Bu email allaqachon ro‘yxatdan o‘tgan', 'error');
      } else {
        const ok = await signInLocal(email, password);
        if (!ok) showToast('Email yoki parol noto‘g‘ri', 'error');
      }
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="min-h-screen flex items-center justify-center bg-[#0B0E14] text-[#F1F5FF] p-4 relative overflow-hidden">
      <div
        className="absolute inset-0 pointer-events-none opacity-45"
        style={{
          background:
            'radial-gradient(circle at 25% 25%, rgba(139,124,255,0.22), transparent 45%), radial-gradient(circle at 75% 75%, rgba(56,211,216,0.18), transparent 50%)',
        }}
      />

      <div className="relative z-10 w-full max-w-md rounded-3xl bg-[#121722] border border-[#2C364A] p-7 space-y-6 shadow-2xl">
        <div className="flex flex-col items-center text-center space-y-2">
          <UzStarLogo size={54} />
          <h1 className="font-display text-2xl font-bold">{strings.authTitle}</h1>
          <p className="text-xs text-[#8E9BB5]">{strings.authSubtitle}</p>
        </div>

        <div className="grid grid-cols-2 rounded-xl bg-[#0B0E14] p-1 border border-[#1E2636]">
          <button
            type="button"
            onClick={() => setMode('signin')}
            className={`py-2 rounded-lg text-xs font-semibold cursor-pointer ${
              mode === 'signin' ? 'bg-[#8B7CFF] text-white' : 'text-[#8E9BB5]'
            }`}
          >
            {strings.signIn}
          </button>
          <button
            type="button"
            onClick={() => setMode('register')}
            className={`py-2 rounded-lg text-xs font-semibold cursor-pointer ${
              mode === 'register' ? 'bg-[#8B7CFF] text-white' : 'text-[#8E9BB5]'
            }`}
          >
            {strings.register}
          </button>
        </div>

        <form onSubmit={handleSubmit} className="space-y-3.5">
          {mode === 'register' && (
            <div className="relative">
              <User className="w-4 h-4 text-[#8E9BB5] absolute left-3 top-1/2 -translate-y-1/2" />
              <input
                required
                placeholder="Ismingiz"
                value={name}
                onChange={(e) => setName(e.target.value)}
                className="w-full rounded-xl bg-[#0B0E14] border border-[#2C364A] pl-9 pr-3 py-2.5 text-sm focus:outline-none focus:border-[#8B7CFF]"
              />
            </div>
          )}

          <div className="relative">
            <Mail className="w-4 h-4 text-[#8E9BB5] absolute left-3 top-1/2 -translate-y-1/2" />
            <input
              type="email"
              required
              placeholder="Email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              className="w-full rounded-xl bg-[#0B0E14] border border-[#2C364A] pl-9 pr-3 py-2.5 text-sm focus:outline-none focus:border-[#8B7CFF]"
            />
          </div>

          <div className="relative">
            <Lock className="w-4 h-4 text-[#8E9BB5] absolute left-3 top-1/2 -translate-y-1/2" />
            <input
              type="password"
              required
              placeholder="Parol"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              className="w-full rounded-xl bg-[#0B0E14] border border-[#2C364A] pl-9 pr-3 py-2.5 text-sm focus:outline-none focus:border-[#8B7CFF]"
            />
          </div>

          <GradientPrimaryButton type="submit" disabled={loading} className="w-full py-3">
            {mode === 'signin' ? strings.signIn : strings.register}
          </GradientPrimaryButton>
        </form>

        <button
          type="button"
          onClick={() => setRoute('HOME')}
          className="w-full text-center text-xs text-[#8E9BB5] hover:text-[#38D3D8] cursor-pointer"
        >
          Mehmon sifatida davom etish →
        </button>
      </div>
    </div>
  );
};
