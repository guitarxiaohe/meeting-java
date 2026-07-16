package com.xiaohe.system.mapper;

import java.util.Date;
import java.util.List;
import org.apache.ibatis.annotations.Param;
import com.xiaohe.common.core.domain.entity.SysUser;
import com.xiaohe.common.core.domain.vo.OperatorUserVo;

/**
 * 用户表 数据层
 * 
 * @author xiaohe
 */
public interface SysUserMapper
{
    /**
     * 根据条件分页查询用户列表
     * 
     * @param sysUser 用户信息
     * @return 用户信息集合信息
     */
    public List<SysUser> selectUserList(SysUser sysUser);

    /**
     * 根据条件分页查询未已配用户角色列表
     * 
     * @param user 用户信息
     * @return 用户信息集合信息
     */
    public List<SysUser> selectAllocatedList(SysUser user);

    /**
     * 根据条件分页查询未分配用户角色列表
     * 
     * @param user 用户信息
     * @return 用户信息集合信息
     */
    public List<SysUser> selectUnallocatedList(SysUser user);

    /**
     * 通过用户名查询用户
     * 
     * @param userName 用户名
     * @return 用户对象信息
     */
    public SysUser selectUserByUserName(String userName);

    /**
     * 通过用户ID查询用户
     * 
     * @param userId 用户ID
     * @return 用户对象信息
     */
    public SysUser selectUserById(Long userId);

    /**
     * 按用户ID批量查询简要信息（头像、昵称、性别、部门名），用于审计展示
     */
    List<OperatorUserVo> selectOperatorUserListByIds(@Param("userIds") List<Long> userIds);

    /**
     * 按用户账号批量查询简要信息（头像、昵称、性别、部门名），用于审计展示
     */
    List<OperatorUserVo> selectOperatorUserListByUserNames(@Param("userNames") List<String> userNames);

    /**
     * 新增用户信息
     * 
     * @param user 用户信息
     * @return 结果
     */
    public int insertUser(SysUser user);

    /**
     * 修改用户信息
     * 
     * @param user 用户信息
     * @return 结果
     */
    public int updateUser(SysUser user);

    /**
     * 修改用户头像
     * 
     * @param userName 用户名
     * @param avatar 头像地址
     * @return 结果
     */
    public int updateUserAvatar(@Param("userName") String userName, @Param("avatar") String avatar);

    /**
     * 重置用户密码
     * 
     * @param userName 用户名
     * @param password 密码
     * @param pwdUpdateDate 密码更新时间
     * @return 结果
     */
    public int resetUserPwd(@Param("userName") String userName, @Param("password") String password,
            @Param("pwdUpdateDate") Date pwdUpdateDate);

    /**
     * 通过用户ID重置密码
     *
     * @param userId 用户ID
     * @param password 密码
     * @param pwdUpdateDate 密码更新时间
     * @param updateBy 更新人
     * @return 结果
     */
    public int resetUserPwdByUserId(@Param("userId") Long userId, @Param("password") String password,
            @Param("pwdUpdateDate") Date pwdUpdateDate, @Param("updateBy") String updateBy);

    /**
     * 通过用户ID删除用户
     * 
     * @param userId 用户ID
     * @return 结果
     */
    public int deleteUserById(Long userId);

    /**
     * 批量删除用户信息
     * 
     * @param userIds 需要删除的用户ID
     * @return 结果
     */
    public int deleteUserByIds(Long[] userIds);

    /**
     * 校验用户名称是否唯一
     * 
     * @param userName 用户名称
     * @return 结果
     */
    public int checkUserNameUnique(String userName);

    /**
     * 校验手机号码是否唯一
     *
     * @param phonenumber 手机号码
     * @return 结果
     */
    public SysUser checkPhoneUnique(String phonenumber);

    /**
     * 校验email是否唯一
     *
     * @param email 用户邮箱
     * @return 结果
     */
    public SysUser checkEmailUnique(String email);


    /**
     * 通过用户ID批量查询用户
     *
     * @param userIds 用户ID
     * @return 用户对象信息
     */
    public List<SysUser> selectUserByIds(@Param("userIds") List<Long> userIds);

    /**
     * 通过 openId 查询用户
     */
    public SysUser selectUserByOpenId(String openId);
}
