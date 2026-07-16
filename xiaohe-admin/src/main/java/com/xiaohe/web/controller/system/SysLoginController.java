package com.xiaohe.web.controller.system;
import java.util.List;
import java.util.Set;
import com.xiaohe.common.core.controller.BaseController;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import com.xiaohe.common.constant.Constants;
import com.xiaohe.common.core.domain.AjaxResult;
import com.xiaohe.common.core.domain.entity.SysMenu;
import com.xiaohe.common.core.domain.entity.SysUser;
import com.xiaohe.common.core.domain.model.LoginBody;
import com.xiaohe.common.utils.SecurityUtils;
import com.xiaohe.framework.web.service.SysLoginService;
import com.xiaohe.framework.web.service.SysPermissionService;
import com.xiaohe.system.service.ISysMenuService;
import com.xiaohe.system.service.ISysUserService;


/**
 * 登录验证
 *
 * @author xiaohe
 */
@RestController
public class SysLoginController extends BaseController {


    @Autowired
    private SysLoginService loginService;

    @Autowired
    private ISysMenuService menuService;

    @Autowired
    private SysPermissionService permissionService;

    @Autowired
    private ISysUserService userService;




    /**
     * 登录方法
     *
     * @param loginBody 登录信息
     * @return 结果
     */
    @PostMapping("/login")
    public AjaxResult login(@RequestBody LoginBody loginBody) {
        AjaxResult ajax = AjaxResult.success();
        // 生成令牌
        String token = loginService.login(loginBody.getUsername(), loginBody.getPassword(), loginBody.getCode(),
                loginBody.getUuid());
        ajax.put(Constants.TOKEN, token);
        return ajax;
    }

    /**
     * 获取用户信息
     *
     * @return 用户信息
     */
    @GetMapping("getInfo")
    public AjaxResult getInfo() {
        SysUser user = SecurityUtils.getLoginUser().getUser();
        boolean needUpdatePassword = userService.isInitPasswordNeedModify(user);
        user.setNeedUpdatePassword(needUpdatePassword);
        // 角色集合
        Set<String> roles = permissionService.getRolePermission(user);
        // 权限集合
        Set<String> permissions = permissionService.getMenuPermission(user);
        AjaxResult ajax = AjaxResult.success();
        ajax.put("user", user);
        ajax.put("roles", roles);
        ajax.put("permissions", permissions);
        ajax.put("needUpdatePassword", needUpdatePassword);
        return ajax;
    }

    /**
     * 获取路由信息
     *
     * @return 路由信息
     */
    @GetMapping("getRouters")
    public AjaxResult getRouters() {
        Long userId = SecurityUtils.getUserId();
        List<SysMenu> menus = menuService.selectMenuTreeByUserId(userId);
        return AjaxResult.success(menuService.buildMenus(menus));
    }

}
