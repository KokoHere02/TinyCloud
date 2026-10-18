package org.springframework.example;

import org.springframework.context.support.ClassPathXmlApplicationContext;
import org.springframework.example.entity.User;
import org.springframework.example.mapper.UserMapper;
import org.springframework.example.service.UserServiceByTransaction;

/** 独立事务示例入口：由 XML 注册 Mapper 和事务基础设施，不依赖包扫描或 Tomcat。 */
public class UserTransactionExample {

    /** IDE 运行需添加 VM 参数：--add-opens=java.base/java.lang=ALL-UNNAMED。 */
    public static void main(String[] args) throws Exception {
        ClassPathXmlApplicationContext context = new ClassPathXmlApplicationContext(new String[] {
                "classpath:annotation-infrastructure.xml", "classpath:transaction-datasource.xml",
                "classpath:transaction-context.xml"});
        try {
            UserMapper mapper = context.getBean(UserMapper.class);
            UserServiceByTransaction service = context.getBean(UserServiceByTransaction.class);
            // 使用四个未占用的 ID；成功例子的两条记录会保留在数据库中。
            int[] ids = {910001, 910002, 910003, 910004};
            for (int id : ids) {
                if (!mapper.selectById(id).isEmpty()) {
                    throw new IllegalStateException("示例 ID 已存在，请更换 ids：" + id);
                }
            }

            int inserted = service.insertTwoUsers(user(ids[0], "事务提交甲"), user(ids[1], "事务提交乙"));
            System.out.println("提交例子：插入 " + inserted + " 条，查询到 "
                    + (mapper.selectById(ids[0]).size() + mapper.selectById(ids[1]).size()) + " 条");

            try {
                service.insertTwoUsersAndRollback(user(ids[2], "事务回滚甲"), user(ids[3], "事务回滚乙"));
            } catch (IllegalStateException expected) {
                System.out.println(expected.getMessage());
            }
            System.out.println("回滚例子：查询到 "
                    + (mapper.selectById(ids[2]).size() + mapper.selectById(ids[3]).size()) + " 条，应为 0");
        } finally {
            context.close();
        }
    }

    private static User user(int id, String name) {
        User user = new User();
        user.setId(id);
        user.setName(name);
        user.setAge(20);
        return user;
    }
}
