import { configureStore, createSlice, PayloadAction } from '@reduxjs/toolkit';
import { UserProfile } from '../types';

interface AuthState {
  token: string | null;
  refreshToken: string | null;
  user: UserProfile | null;
}

const initialState: AuthState = {
  token: localStorage.getItem('billing_access_token'),
  refreshToken: localStorage.getItem('billing_refresh_token'),
  user: null,
};

const authSlice = createSlice({
  name: 'auth',
  initialState,
  reducers: {
    setCredentials(
      state,
      action: PayloadAction<{ accessToken: string; refreshToken: string }>,
    ) {
      state.token = action.payload.accessToken;
      state.refreshToken = action.payload.refreshToken;
      localStorage.setItem('billing_access_token', action.payload.accessToken);
      localStorage.setItem('billing_refresh_token', action.payload.refreshToken);
    },
    setUser(state, action: PayloadAction<UserProfile>) {
      state.user = action.payload;
    },
    logout(state) {
      state.token = null;
      state.refreshToken = null;
      state.user = null;
      localStorage.removeItem('billing_access_token');
      localStorage.removeItem('billing_refresh_token');
    },
  },
});

export const { setCredentials, setUser, logout } = authSlice.actions;

export const store = configureStore({
  reducer: {
    auth: authSlice.reducer,
  },
});

export type RootState = ReturnType<typeof store.getState>;
export type AppDispatch = typeof store.dispatch;
