import React, { createContext, useCallback, useContext, useEffect, useState } from 'react';
import api from '../services/api';

const AppContext = createContext();

export const AppProvider = ({ children }) => {
  const [user, setUser] = useState(() => {
    const saved = localStorage.getItem('user');
    return saved ? JSON.parse(saved) : null;
  });

  const [branches, setBranches] = useState([]);
  const [selectedBranch, setSelectedBranchState] = useState(null);
  const [branchesLoading, setBranchesLoading] = useState(false);

  const selectBranch = useCallback((branch) => {
    if (!branch) {
      setSelectedBranchState(null);
      localStorage.removeItem('selectedBranchId');
      return;
    }
    setSelectedBranchState(branch);
    localStorage.setItem('selectedBranchId', branch.id.toString());
  }, []);

  const loadBranches = useCallback(async () => {
    setBranchesLoading(true);
    try {
      const res = await api.get('/branches');
      const list = res.data || [];
      setBranches(list);

      if (list.length === 0) {
        setSelectedBranchState(null);
        localStorage.removeItem('selectedBranchId');
        return list;
      }

      const savedId = localStorage.getItem('selectedBranchId');
      const saved = list.find((branch) => branch.id.toString() === savedId);
      setSelectedBranchState((current) => {
        const currentMatch = current ? list.find((branch) => branch.id === current.id) : null;
        const chosen = currentMatch || saved || list[0];
        localStorage.setItem('selectedBranchId', chosen.id.toString());
        return chosen;
      });
      return list;
    } catch (err) {
      console.error('Failed to load branches', err);
      return [];
    } finally {
      setBranchesLoading(false);
    }
  }, []);

  const updateUser = useCallback((patch) => {
    setUser((current) => {
      const next = { ...(current || {}), ...patch };
      localStorage.setItem('user', JSON.stringify(next));
      return next;
    });
  }, []);

  const refreshProfile = useCallback(async () => {
    try {
      const res = await api.get('/auth/me');
      setUser(res.data);
      localStorage.setItem('user', JSON.stringify(res.data));
      return res.data;
    } catch {
      return null;
    }
  }, []);

  useEffect(() => {
    if (!user) {
      setBranches([]);
      setSelectedBranchState(null);
      return;
    }
    loadBranches();
    refreshProfile();
    // Re-run only when the signed-in teacher changes; the profile object updates independently.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [user?.teacherId, loadBranches, refreshProfile]);

  const changeBranch = selectBranch;

  const login = useCallback((authResponse) => {
    const { token, ...profile } = authResponse;
    localStorage.setItem('token', token);
    localStorage.setItem('user', JSON.stringify(profile));
    setUser(profile);
  }, []);

  const logout = useCallback(async () => {
    try {
      await api.post('/auth/logout');
    } catch {
      // The token may already be expired; local cleanup still applies.
    }
    localStorage.removeItem('token');
    localStorage.removeItem('user');
    localStorage.removeItem('selectedBranchId');
    setUser(null);
    setBranches([]);
    setSelectedBranchState(null);
  }, []);

  return (
    <AppContext.Provider
      value={{
        user,
        branches,
        selectedBranch,
        branchesLoading,
        changeBranch,
        loadBranches,
        refreshBranches: loadBranches,
        refreshProfile,
        updateUser,
        login,
        logout,
      }}
    >
      {children}
    </AppContext.Provider>
  );
};

export const useApp = () => useContext(AppContext);
