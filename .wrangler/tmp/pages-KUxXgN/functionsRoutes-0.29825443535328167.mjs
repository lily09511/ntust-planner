import { onRequest as __api_group__code__js_onRequest } from "/home/claude/repo-ntust/functions/api/group/[code].js"
import { onRequestPost as __api_group_index_js_onRequestPost } from "/home/claude/repo-ntust/functions/api/group/index.js"

export const routes = [
    {
      routePath: "/api/group/:code",
      mountPath: "/api/group",
      method: "",
      middlewares: [],
      modules: [__api_group__code__js_onRequest],
    },
  {
      routePath: "/api/group",
      mountPath: "/api/group",
      method: "POST",
      middlewares: [],
      modules: [__api_group_index_js_onRequestPost],
    },
  ]