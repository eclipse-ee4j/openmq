#
# Copyright (c) 2026 Contributors to the Eclipse Foundation
#
# This program and the accompanying materials are made available under the
# terms of the Eclipse Distribution License v. 1.0, which is available at
# http://www.eclipse.org/org/documents/edl-v10.php.
#
# SPDX-License-Identifier: BSD-3-Clause
#

#############################################################################
#
# A simple script to acknowledge a JMS text message in STOMP 1.2
# client-individual mode.
#
# It sends a message, receives it with ack:client-individual and
# acknowledges it with an ACK frame that requests a receipt. The broker must
# answer with a RECEIPT, not an ERROR. A second connection then checks that
# the acknowledged message is gone from the destination.
#
# Exits with 0 on success, 1 if the broker's behaviour is wrong, 2 on any
# other error.
#
require 'getoptlong'
require 'socket'
require 'uri'

$host = nil
$dst = "ackIndividualQ"
$user = "guest"
$passcode = "guest"
$timeout = 10
$text = "client-individual ACK test #{Time.now.to_i}"

# Function to print usage
def usage
  puts
  puts "usage: ruby AckIndividualMsg.rb [options]"
  puts
  puts "where options include:"
  puts "  -h               Usage"
  puts "  -s <host:port>   Specify the STOMP server host and port."
  puts "  -d <name>        Specify the queue name. Default is ackIndividualQ."
  puts "  -u <user>        Specify the user name. Default is guest."
  puts "  -p <passcode>    Specify the passcode. Default is guest."
  puts
  exit 2
end

# Function to parse command line arguments
def parseArgs
  begin
    opts = GetoptLong.new(
      [ '--h', '-h', GetoptLong::NO_ARGUMENT ],
      [ '--d', '-d', GetoptLong::REQUIRED_ARGUMENT ],
      [ '--s', '-s', GetoptLong::REQUIRED_ARGUMENT ],
      [ '--u', '-u', GetoptLong::REQUIRED_ARGUMENT ],
      [ '--p', '-p', GetoptLong::REQUIRED_ARGUMENT ],
    )
    opts.each do |opt, arg|
      case opt
        when '--h'
          usage()
        when '--d'
          $dst = arg
        when '--u'
          $user = arg
        when '--p'
          $passcode = arg
        when '--s'
          $host = arg
      end
    end
  rescue GetoptLong::Error
    usage()
  end

  if $host == nil
    puts "Please specify the STOMP server host and port!"
    usage()
  end
end

# Function to transmit a frame
def doTransmit(socket, command, headers={}, body="")
  puts "\n>>> #{command} #{headers.inspect}"
  socket.write "#{command}\n"
  headers.each do | k,v |
    socket.write "#{k}:#{v}\n"
  end
  socket.write "\n"
  socket.write body
  socket.write "\0"
  socket.flush
end

# Function to read one frame
#    Returns [command, headers, body]; nil if nothing arrives in time.
#    Header values are returned as sent by the broker (still escaped), so
#    they can be sent back unchanged.
def getFrame(socket, timeout = $timeout)
  data = ""
  loop do
    if IO.select([socket], nil, nil, timeout) == nil
      return nil
    end
    c = socket.read(1)
    raise "Connection closed by the server" if c == nil
    # skip EOLs between frames (heart-beats, trailing EOL after NULL)
    next if data.empty? && (c == "\n" || c == "\r")
    break if c == "\0"
    data << c
  end
  head, body = data.split(/\r?\n\r?\n/, 2)
  lines = head.split(/\r?\n/)
  command = lines.shift
  headers = {}
  lines.each do | line |
    k, v = line.split(":", 2)
    headers[k] = v unless headers.has_key?(k)  # first occurrence wins
  end
  puts "<<< #{command} #{headers.inspect} #{(body || "").inspect}"
  return [command, headers, body || ""]
end

# Function to read one frame and check its command
#    Raise exception if another frame (or none) arrives
def expectFrame(socket, command)
  frame = getFrame(socket)
  raise "No #{command} frame within #{$timeout} s" if frame == nil
  raise "Expected #{command}, got #{frame[0]}: #{frame[1]['message']}" if frame[0] != command
  return frame
end

# Function to open a STOMP 1.2 connection
def doConnect
  url = URI.parse("tcp://#{$host}")
  socket = TCPSocket::new(url.host, url.port)
  doTransmit(socket, "CONNECT", { "accept-version" => "1.2",
    "host" => url.host, "login" => $user, "passcode" => $passcode })
  expectFrame(socket, "CONNECTED")
  return socket
end

# Function to close a STOMP connection
def doDisconnect(socket)
  doTransmit(socket, "DISCONNECT", { "receipt" => "disconnect-1" })
  expectFrame(socket, "RECEIPT")
  socket.close
end

# Main program
begin
  parseArgs()
  puts "STOMP Server: #{$host}, Destination: /queue/#{$dst}"
  destination = "/queue/#{$dst}"

  socket = doConnect()

  # Send a message
  doTransmit(socket, "SEND", { "destination" => destination,
    "receipt" => "send-1" }, $text)
  expectFrame(socket, "RECEIPT")

  # Receive it in client-individual mode
  doTransmit(socket, "SUBSCRIBE", { "id" => "0",
    "destination" => destination, "ack" => "client-individual" })
  msg = nil
  loop do
    msg = expectFrame(socket, "MESSAGE")
    break if msg[2] == $text
    puts "(skipping an older message on #{destination})"
  end
  ack = msg[1]["ack"]
  raise "MESSAGE frame has no ack header" if ack == nil

  # Acknowledge it; the broker must answer with a RECEIPT
  doTransmit(socket, "ACK", { "id" => ack, "receipt" => "ack-1" })
  reply = getFrame(socket)
  if reply == nil
    puts "\nFAILED: no reply to the ACK within #{$timeout} s"
    exit 1
  elsif reply[0] == "ERROR"
    puts "\nFAILED: the broker answered the ACK with ERROR: #{reply[1]['message']}"
    exit 1
  elsif reply[0] != "RECEIPT" || reply[1]["receipt-id"] != "ack-1"
    puts "\nFAILED: expected RECEIPT ack-1, got #{reply[0]} #{reply[1].inspect}"
    exit 1
  end
  doDisconnect(socket)

  # The acknowledged message must be gone
  socket = doConnect()
  doTransmit(socket, "SUBSCRIBE", { "id" => "0",
    "destination" => destination, "ack" => "auto" })
  frame = getFrame(socket, 3)
  if frame != nil && frame[0] == "MESSAGE" && frame[2] == $text
    puts "\nFAILED: the acknowledged message was delivered again"
    exit 1
  end
  doDisconnect(socket)

  puts "\nPASSED: ACK in client-individual mode answered with RECEIPT"
  exit 0
rescue SystemExit
  raise
rescue Exception => e
  puts "\nError: #{e.message}"
  exit 2
end
