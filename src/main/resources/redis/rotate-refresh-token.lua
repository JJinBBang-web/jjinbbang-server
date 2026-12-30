-- 리프레시 토큰을 확인하고 교체한다. 동시 요청이 끼어들지 못하게 한 번에 실행한다.
-- KEYS[1] 로그인 정보 (userId, current)   KEYS[2] 직전 교체 기록 (previous, next)
-- ARGV[1] 받은 토큰의 해시   ARGV[2] 새 토큰의 해시   ARGV[3] 새 토큰
-- ARGV[4] 로그인 유지 시간(ms)   ARGV[5] 직전 토큰 허용 시간(ms)
local current = redis.call('HGET', KEYS[1], 'current')
if not current then
	return {'NOT_FOUND'}
end

if current == ARGV[1] then
	redis.call('HSET', KEYS[1], 'current', ARGV[2])
	redis.call('PEXPIRE', KEYS[1], ARGV[4])
	redis.call('HSET', KEYS[2], 'previous', ARGV[1], 'next', ARGV[3])
	redis.call('PEXPIRE', KEYS[2], ARGV[5])
	return {'ROTATED', redis.call('HGET', KEYS[1], 'userId'), ARGV[3]}
end

-- 동시에 온 요청에는 이미 만든 새 토큰을 똑같이 준다. 따로 만들면 하나는 곧 못 쓰게 된다.
if redis.call('HGET', KEYS[2], 'previous') == ARGV[1] then
	return {'ROTATED', redis.call('HGET', KEYS[1], 'userId'), redis.call('HGET', KEYS[2], 'next')}
end

redis.call('DEL', KEYS[1], KEYS[2])
return {'REUSED'}
