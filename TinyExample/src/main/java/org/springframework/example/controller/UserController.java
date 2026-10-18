package org.springframework.example.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.example.entity.User;
import org.springframework.example.service.UserServiceV1;
import org.springframework.example.service.UserServiceV2;
import org.springframework.stereotype.Controller;
import org.springframework.web.annotations.PathVariable;
import org.springframework.web.annotations.RequestBody;
import org.springframework.web.annotations.RequestMapping;
import org.springframework.web.annotations.ResponseBody;
import org.springframework.web.enums.RequestMethod;

/**
 * @author hch
 * @date 2026/10/7
 */
@Controller
@RequestMapping("/api")
public class UserController {

	@Autowired
	private UserServiceV1 userServiceV1;
	@Autowired
	private UserServiceV2 userServiceV2;

	@ResponseBody
	@RequestMapping(value = "/user/list",method = RequestMethod.GET)
	public List<User> list() {
		return userServiceV1.findAll();
	}

	@ResponseBody
	@RequestMapping(value = "/user",method = RequestMethod.POST)
	public int insert(@RequestBody User user)  {
		return userServiceV1.insert(user);
	}

	@ResponseBody
	@RequestMapping(value = "/user",method = RequestMethod.PUT)
	public int update(@RequestBody User user) {
		return userServiceV1.updateById(user);
	}

	@ResponseBody
	@RequestMapping(value = "/user/{id}",method = RequestMethod.DELETE)
	public void deleteById(@PathVariable("id") int id) {
		userServiceV1.deleteById(id);
	}


	@ResponseBody
	@RequestMapping(value = "/v2/user/list",method = RequestMethod.GET)
	public List<User> listv2() {
		return userServiceV2.findAll();
	}

	@ResponseBody
	@RequestMapping(value = "/v2/user",method = RequestMethod.POST)
	public int insertv2(@RequestBody User user)  {
		return userServiceV2.insert(user);
	}

	@ResponseBody
	@RequestMapping(value = "/v2/user",method = RequestMethod.PUT)
	public int updatev2(@RequestBody User user) {
		return userServiceV2.updateById(user);
	}

	@ResponseBody
	@RequestMapping(value = "/v2/user/{id}",method = RequestMethod.DELETE)
	public void deleteByIdv2(@PathVariable("id") int id) {
		userServiceV2.deleteById(id);
	}

}