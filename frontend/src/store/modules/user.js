// Read identity and grants from the Java JWT session.
import { defineStore } from "pinia";
import { login, getInfo, logout } from "@/api/login";
import { getToken, setToken, removeToken } from "@/utils/auth";
export default defineStore("user", {
  state: () => ({
    token: getToken() || "",
    roles: [],
    permissions: [],
    name: "",
    username: "",
    loaded: false,
  }),
  actions: {
    async Login(credentials) {
      const response = await login(credentials);
      if (!response.data?.accessToken)
        throw new Error("The identity service did not return a token.");
      this.token = response.data.accessToken;
      setToken(this.token);
      try { await this.GetInfo(); }
      catch (error) { removeToken(); this.$reset(); this.token = ''; throw error; }
    },
    async GetInfo() {
      const response = await getInfo();
      this.roles = (response.data?.roles || []).map(role => role.toLowerCase());
      this.permissions = response.data?.permissions || [];
      this.name = response.data?.username || "Workspace user";
      this.username = response.data?.username || "";
      this.loaded = true;
    },
    async LogOut() {
      try {
        if (this.token) await logout();
      } finally {
        removeToken();
        this.$reset();
        this.token = '';
      }
    },
  },
});
