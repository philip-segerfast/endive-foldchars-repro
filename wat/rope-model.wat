;; Hand-written model of kotlin.String.foldChars: a "rope" of strings linked by
;; $left, each holding a char array, flattened in place by a loop that reads
;; $chars of every link and writes the result back with struct.set.
(module
  (rec
    (type $CharArray (array (mut i16)))
    (type $Str (struct
      (field $length (mut i32))
      (field $chars (mut (ref null $CharArray)))
      (field $left (mut (ref null $Str))))))

  (func $fold (param $this (ref null $Str))
    (local $stringLength i32)
    (local $newArray (ref null $CharArray))
    (local $currentStartIndex i32)
    (local $cur (ref null $Str))
    (local $curChars (ref null $CharArray))
    (local $curLen i32)

    local.get $this
    struct.get $Str $length
    local.tee $stringLength
    array.new_default $CharArray
    local.set $newArray

    local.get $stringLength
    local.set $currentStartIndex
    local.get $this
    local.set $cur

    loop
      block
        local.get $cur
        ref.is_null
        i32.eqz
        i32.eqz
        br_if 0

        local.get $cur
        struct.get $Str $chars
        local.tee $curChars
        array.len
        local.set $curLen

        local.get $currentStartIndex
        local.get $curLen
        i32.sub
        local.set $currentStartIndex

        local.get $newArray
        local.get $currentStartIndex
        local.get $curChars
        i32.const 0
        local.get $curLen
        array.copy $CharArray $CharArray

        local.get $cur
        struct.get $Str $left
        local.set $cur
        br 1
      end
    end

    local.get $this
    local.get $newArray
    struct.set $Str $chars
    local.get $this
    ref.null none
    struct.set $Str $left
  )

  ;; Returns $chars, folding first when the string is still a sum.
  (func $getChars (param $this (ref null $Str)) (result (ref null $CharArray))
    local.get $this
    struct.get $Str $left
    ref.is_null
    i32.eqz
    if
      local.get $this
      call $fold
    end
    local.get $this
    struct.get $Str $chars
  )

  (func $leaf (param $n i32) (result (ref null $Str))
    (local $a (ref null $CharArray))
    local.get $n
    array.new_default $CharArray
    local.set $a
    local.get $n
    local.get $a
    ref.null none
    struct.new $Str
  )

  (func (export "_start")
    (local $a (ref null $Str)) (local $b (ref null $Str)) (local $c (ref null $Str))
    ;; a = leaf(3); b = a + leaf(4); c = b + leaf(5)
    i32.const 3
    call $leaf
    local.set $a

    ;; A sum node carries the RIGHT part's chars and points left, so every
    ;; node's $chars is non-null -- the invariant the real algorithm relies on.
    i32.const 7
    i32.const 4
    array.new_default $CharArray
    local.get $a
    struct.new $Str
    local.set $b

    i32.const 12
    i32.const 5
    array.new_default $CharArray
    local.get $b
    struct.new $Str
    local.set $c

    ;; Folding c walks into b, whose own chars were never materialised.
    local.get $c
    call $getChars
    array.len
    drop
  )
)
